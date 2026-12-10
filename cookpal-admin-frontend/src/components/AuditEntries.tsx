import {Chip} from '@mui/material';
import {useCallback, useMemo} from 'react';
import {
  AUDIT_ACTIONS, AUDIT_OUTCOMES, AuditAction, AuditCredential, AuditEntry, AuditLogApi, AuditOutcome, AuditSearch, UsersApi,
} from '../api';
import {useCollection} from '../hooks/useAsyncData';
import {CollectionScreen} from './collection/CollectionScreen';
import {recencyRange} from './collection/fieldValues';
import {FieldDefinition, FieldOption, ServerRequest} from './collection/types';
import {wordsOf} from './enumLabels';

const OUTCOME_COLORS: Record<AuditOutcome, 'success' | 'warning' | 'error'> = {
  SUCCEEDED: 'success',
  REFUSED: 'warning',
  FAILED: 'error',
};

export const CREDENTIAL_LABELS: Record<AuditCredential, string> = {
  SESSION: 'Signed in',
  API_KEY: 'API key',
  NONE: 'Not signed in',
};

const optionsOf = (labels: Record<string, string>): FieldOption[] =>
  Object.entries(labels).map(([value, label]) => ({value, label}));

const asWords = (values: readonly string[]): FieldOption[] => values.map((value) => ({value, label: wordsOf(value)}));

const joined = (values?: string[]) => values?.length ? values.join(',') : undefined;

/** The reader's view as the audit log api's parameters; field keys are the server's sort properties. */
function searchOf(request: ServerRequest, action?: AuditAction): AuditSearch {
  const period = request.filters.at?.length ? recencyRange(request.filters.at[0]) : {};
  return {
    action: action ?? joined(request.filters.action),
    outcome: joined(request.filters.outcome),
    credential: joined(request.filters.credential),
    userId: joined(request.filters.user),
    from: period.from?.toISOString(),
    to: period.to?.toISOString(),
    q: request.query.trim() || undefined,
    sort: request.sort.key + ',' + (request.sort.descending ? 'desc' : 'asc'),
    page: request.page,
    size: request.pageSize,
  };
}

/** The raw log, paged on the server; given an action, only that action's entries. */
export const AuditEntries = (props: {title: string, action?: AuditAction}) => {
  const users = useCollection(UsersApi.getAll);
  const {action} = props;

  const fields = useMemo<FieldDefinition<AuditEntry>[]>(() => [
    {key: 'at', label: 'At', kind: 'datetime', width: 180, filter: 'recency'},
    {
      key: 'user',
      label: 'Person',
      width: 220,
      value: (entry) => entry.emailAddress ?? (entry.userId ? '#' + entry.userId : 'Nobody'),
      filter: 'options',
      options: users.data.map((user) => ({value: String(user.userId), label: user.emailAddress})),
      sortable: false,
    },
    ...(action ? [] : [{
      key: 'action',
      label: 'Action',
      width: 220,
      value: (entry: AuditEntry) => wordsOf(entry.action),
      filter: 'options' as const,
      options: asWords(AUDIT_ACTIONS),
    }]),
    {
      key: 'outcome',
      label: 'Outcome',
      width: 120,
      render: (entry) => <Chip size="small" color={OUTCOME_COLORS[entry.outcome]} label={wordsOf(entry.outcome)} />,
      filter: 'options',
      options: asWords(AUDIT_OUTCOMES),
    },
    {key: 'status', label: 'Status', kind: 'number', width: 90, importance: 'secondary'},
    {key: 'reason', label: 'Reason', width: 180, importance: 'secondary'},
    {
      key: 'credential',
      label: 'Caller',
      width: 140,
      importance: 'secondary',
      value: (entry) => CREDENTIAL_LABELS[entry.credential],
      filter: 'options',
      options: optionsOf(CREDENTIAL_LABELS),
    },
    {
      key: 'targetId',
      label: 'Target',
      width: 160,
      importance: 'secondary',
      value: (entry) => entry.targetType ? wordsOf(entry.targetType) + ' ' + (entry.targetId ?? '') : null,
    },
    {key: 'householdName', label: 'Household', importance: 'reference', sortable: false},
    {
      key: 'details',
      label: 'Details',
      width: 260,
      importance: 'secondary',
      sortable: false,
      value: (entry) => Object.entries(entry.details).map(([key, value]) => wordsOf(key) + ': ' + value).join(', '),
    },
  ], [users.data, action]);

  const load = useCallback(
      (request: ServerRequest) => AuditLogApi.search(searchOf(request, action)),
      [action],
  );

  return (
    <CollectionScreen
      title={props.title}
      fields={fields}
      server={load}
      getRowId={(entry) => entry.id}
      detailsTitle={(entry) => wordsOf(entry.action)}
      defaultSort={{key: 'at', descending: true}}
      emptyMessage="Nothing recorded yet"
      searchLabel="Target id or reason"
    />
  );
};
