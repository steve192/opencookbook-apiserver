import {CollectionView, FieldDefinition, FieldImportance, FieldKind, FieldOption, Filters} from './types';

export function valueOf<T>(field: FieldDefinition<T>, row: T): unknown {
  return field.value ? field.value(row) : (row as Record<string, unknown>)[field.key];
}

export function importanceOf<T>(field: FieldDefinition<T>): FieldImportance {
  return field.importance ?? 'primary';
}

// Dates in the reader's timezone, lists comma separated.
export function formatFieldValue(kind: FieldKind | undefined, value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '-';
  }
  switch (kind) {
    case 'date':
      return localDateOf(String(value)).toLocaleDateString();
    case 'datetime':
      return new Date(String(value)).toLocaleString();
    case 'boolean':
      return value ? 'Yes' : 'No';
    case 'list':
      return Array.isArray(value) ? value.join(', ') : String(value);
    default:
      return String(value);
  }
}

// A plain ISO date parsed as UTC would show the previous day west of Greenwich.
function localDateOf(isoDate: string): Date {
  const [year, month, day] = isoDate.split('-').map(Number);
  return new Date(year, month - 1, day);
}

export function formatValue<T>(field: FieldDefinition<T>, row: T): string {
  return formatFieldValue(field.kind, valueOf(field, row));
}

// A whole row as one lowercase string, which is what a search reads.
function searchableText<T>(fields: FieldDefinition<T>[], row: T): string {
  return fields.map((field) => formatValue(field, row)).join(' ').toLowerCase();
}

function compareValues(left: unknown, right: unknown): number {
  const leftMissing = left === null || left === undefined;
  const rightMissing = right === null || right === undefined;
  // Checked as a pair: null and undefined are not === each other but rank the same.
  if (leftMissing || rightMissing) {
    return Number(leftMissing) - Number(rightMissing) === 0 ? 0 : (leftMissing ? -1 : 1);
  }
  if (left === right) {
    return 0;
  }
  if (typeof left === 'number' && typeof right === 'number') {
    return left - right;
  }
  if (typeof left === 'boolean' && typeof right === 'boolean') {
    return Number(left) - Number(right);
  }
  return String(left).localeCompare(String(right));
}

const DAY_MILLIS = 24 * 60 * 60 * 1000;

const RECENCY_CHOICES: FieldOption[] = [
  {value: 'within-7', label: 'Within 7 days'},
  {value: 'within-30', label: 'Within 30 days'},
  {value: 'within-90', label: 'Within 90 days'},
  {value: 'before-30', label: 'Not within 30 days'},
  {value: 'before-90', label: 'Not within 90 days'},
];

/** The period a recency choice stands for; "not within" also holds what never happened. */
export function recencyRange(choice: string, now = Date.now()): {from?: Date, to?: Date} {
  const [kind, days] = choice.split('-');
  const edge = new Date(now - Number(days) * DAY_MILLIS);
  return kind === 'within' ? {from: edge} : {to: edge};
}

function matchesRecency(value: unknown, choice: string, now: number): boolean {
  const {from, to} = recencyRange(choice, now);
  if (value === null || value === undefined || value === '') {
    return !!to;
  }
  const at = new Date(String(value)).getTime();
  return from ? at >= from.getTime() : at < to!.getTime();
}

export function choicesOf<T>(field: FieldDefinition<T>, rows: T[]): FieldOption[] {
  if (field.options) {
    return field.options;
  }
  if (field.filter === 'recency') {
    return RECENCY_CHOICES;
  }
  return [...new Set(rows.map((row) => formatValue(field, row)))]
      .sort((left, right) => left.localeCompare(right))
      .map((value) => ({value, label: value}));
}

export function activeFilterCount(filters: Filters): number {
  return Object.values(filters).filter((chosen) => chosen.length > 0).length;
}

function matchesFilters<T>(fields: FieldDefinition<T>[], row: T, filters: Filters, now: number): boolean {
  return fields.every((field) => {
    const chosen = filters[field.key] ?? [];
    if (chosen.length === 0) {
      return true;
    }
    return field.filter === 'recency' ?
      matchesRecency(valueOf(field, row), chosen[0], now) :
      chosen.includes(formatValue(field, row));
  });
}

/** Rows loaded whole, searched, filtered and sorted as the reader asked. */
export function applyView<T>(fields: FieldDefinition<T>[], rows: T[], view: CollectionView): T[] {
  const needle = view.query.trim().toLowerCase();
  const now = Date.now();
  const matching = rows.filter((row) =>
    (!needle || searchableText(fields, row).includes(needle)) && matchesFilters(fields, row, view.filters, now));
  const field = fields.find((candidate) => candidate.key === view.sort.key);
  if (!field) {
    return matching;
  }
  return matching.sort((left, right) => {
    const order = compareValues(valueOf(field, left), valueOf(field, right));
    return view.sort.descending ? -order : order;
  });
}
