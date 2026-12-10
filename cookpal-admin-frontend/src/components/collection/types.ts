import {PagedModel} from '../../api';
import {ReactNode} from 'react';

export type FieldKind = 'text' | 'number' | 'boolean' | 'date' | 'datetime' | 'list';

/**
 * How much room a field earns. The surfaces are nested: the details panel shows every field,
 * the table shows primary and secondary ones, the phone cards only the primary ones. A
 * secondary column also starts hidden when the table is too narrow to hold everything.
 */
export type FieldImportance = 'primary' | 'secondary' | 'reference';

/** Narrows the rows by the field's values, or by how long ago its date is. Numbers are sorted, not filtered. */
export type FieldFilter = 'options' | 'recency';

export interface FieldOption {
  value: string;
  label: string;
}

/** Drives the table column, the card line, the details panel, the filters and the sort alike. */
export interface FieldDefinition<T> {
  key: string;
  label: string;
  kind?: FieldKind;
  width?: number;
  value?: (row: T) => unknown;
  render?: (row: T) => ReactNode;
  importance?: FieldImportance;
  filter?: FieldFilter;
  /** The choices of an options filter; a list paged on the server cannot read them off its rows. */
  options?: FieldOption[];
  /** False where the server cannot sort by it. */
  sortable?: boolean;
}

/** Per field key, the chosen option values; a recency filter holds one choice. */
export type Filters = Record<string, string[]>;

export interface SortOrder {
  key: string;
  descending: boolean;
}

/** What a reader narrowed a collection to, wherever the narrowing happens. */
export interface CollectionView {
  query: string;
  filters: Filters;
  sort: SortOrder;
}

export interface ServerRequest extends CollectionView {
  page: number;
  pageSize: number;
}

/** Loads one page of a collection too large to load whole; the server searches, filters and sorts. */
export type ServerLoader<T> = (request: ServerRequest) => Promise<PagedModel<T>>;

export interface RowAction<T> {
  label: string;
  icon: ReactNode;
  onRun: (row: T) => unknown;
  hidden?: (row: T) => boolean;
  confirm?: (row: T) => string;
  color?: 'inherit' | 'primary' | 'error';
}

export interface BulkAction<T> {
  label: string;
  icon: ReactNode;
  onRun: (rows: T[]) => unknown;
  confirm?: (rows: T[]) => string;
  destructive?: boolean;
}

export type RowId = string | number;

/** The rows ticked for a bulk action; absent where a collection has none. */
export interface Selection {
  ids: RowId[];
  onChange: (ids: RowId[]) => void;
}
