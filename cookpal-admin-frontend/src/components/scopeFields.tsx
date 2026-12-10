import {Scope} from '../api';
import {FieldDefinition} from './collection/types';

export const scopeLabel = (scope: Scope) => scope.householdName ?? scope.emailAddress ?? '-';

/** Who a list or a plan belongs to, and whether that is a person or a household. */
export function scopeFields<T>(scopeOf: (row: T) => Scope): FieldDefinition<T>[] {
  return [
    {key: 'owner', label: 'Owner', width: 220, value: (row) => scopeLabel(scopeOf(row)), filter: 'options'},
    {
      key: 'ownerKind',
      label: 'Kind',
      width: 120,
      value: (row) => scopeOf(row).householdId ? 'Household' : 'Personal',
      filter: 'options',
    },
  ];
}
