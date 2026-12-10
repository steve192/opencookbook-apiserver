import {Alert, Box, LinearProgress, Paper, Typography, useMediaQuery, useTheme} from '@mui/material';
import {ReactNode, useMemo, useState} from 'react';
import {GridValidRowModel} from '@mui/x-data-grid';
import {AsyncData} from '../../hooks/useAsyncData';
import {ConfirmDialog, Confirmation} from '../ConfirmDialog';
import {CollectionCards} from './CollectionCards';
import {CollectionTable} from './CollectionTable';
import {CollectionToolbar, SelectionBar} from './CollectionToolbar';
import {DetailsDialog} from './DetailsDialog';
import {CollectionRows, useClientRows, useServerRows} from './collectionRows';
import {activeFilterCount} from './fieldValues';
import {BulkAction, CollectionView, FieldDefinition, RowAction, RowId, ServerLoader} from './types';

const PAGE_SIZE = 50;

/** Loaded whole and narrowed here, or paged, narrowed and sorted by the server. */
type Source<T> = {data: AsyncData<T[]>, server?: never} | {server: ServerLoader<T>, data?: never};

type CollectionProps<T> = {
  title: string,
  fields: FieldDefinition<T>[],
  getRowId: (row: T) => RowId,
  rowActions?: RowAction<T>[],
  bulkActions?: BulkAction<T>[],
  onCreate?: () => void,
  createLabel?: string,
  toolbarActions?: {label: string, icon: ReactNode, onRun: () => void}[],
  header?: ReactNode,
  detailsTitle?: (row: T) => string,
  emptyMessage?: string,
  /** Where the search reads less than every column, says what it does read. */
  searchLabel?: string,
  defaultSort?: CollectionView['sort'],
};

// Every list in this panel: a table where there is room for one, cards where there is not.
export function CollectionScreen<T extends GridValidRowModel>(props: Source<T> & CollectionProps<T>) {
  return props.server ?
    <PagedOnServer {...props} server={props.server} /> :
    <LoadedWhole {...props} data={props.data} />;
}

function LoadedWhole<T extends GridValidRowModel>(props: CollectionProps<T> & {data: AsyncData<T[]>}) {
  const state = useCollectionState(props);
  return <CollectionBody {...props} state={state} source={useClientRows(props.data, props.fields, state.view)} />;
}

function PagedOnServer<T extends GridValidRowModel>(props: CollectionProps<T> & {server: ServerLoader<T>}) {
  const state = useCollectionState(props);
  const source = useServerRows(props.server, state.view, state.requested.page, state.requested.pageSize);
  return <CollectionBody {...props} state={state} source={source} />;
}

type CollectionState = ReturnType<typeof useCollectionState>;

// Cards grow by a page at a time; the table turns pages.
function useCollectionState<T>(props: CollectionProps<T>) {
  const asCards = useMediaQuery(useTheme().breakpoints.down('md'));
  const [view, setView] = useState<CollectionView>(() => ({
    query: '',
    filters: {},
    sort: props.defaultSort ??
      {key: props.fields.find((field) => field.sortable !== false)?.key ?? '', descending: false},
  }));
  const [tablePage, setTablePage] = useState({page: 0, pageSize: PAGE_SIZE});
  const [cardLimit, setCardLimit] = useState(PAGE_SIZE);

  const changeView = (change: Partial<CollectionView>) => {
    setView((current) => ({...current, ...change}));
    setTablePage((current) => ({...current, page: 0}));
    setCardLimit(PAGE_SIZE);
  };

  const requested = asCards ? {page: 0, pageSize: cardLimit} : tablePage;
  return {asCards, view, changeView, tablePage, setTablePage, cardLimit,
    showMore: () => setCardLimit(cardLimit + PAGE_SIZE), requested};
}

function CollectionBody<T extends GridValidRowModel>(props: CollectionProps<T> & {
  state: CollectionState,
  source: CollectionRows<T>,
}) {
  const {fields, state, source} = props;
  const {asCards, view, changeView} = state;
  const {rows, status} = source;
  const [selection, setSelection] = useState<RowId[]>([]);
  const [details, setDetails] = useState<T>();
  const [confirmation, setConfirmation] = useState<Confirmation>();

  const {getRowId, rowActions: declaredRowActions, bulkActions: declaredBulkActions} = props;

  const selectedRows = useMemo(
      () => rows.filter((row) => selection.includes(getRowId(row))),
      [rows, selection, getRowId],
  );

  // Held steady: the table rebuilds every column when these change identity, so the screens
  // hand in memoised arrays and setConfirmation is the stable setter from useState.
  const rowActions = useMemo(() => (declaredRowActions ?? []).map((action) => ({
    ...action,
    onRun: (row: T) => {
      if (!action.confirm) {
        action.onRun(row);
        return;
      }
      setConfirmation({
        title: action.label,
        message: action.confirm(row),
        confirmLabel: action.label,
        destructive: action.color === 'error',
        onConfirm: () => action.onRun(row),
      });
    },
  })), [declaredRowActions]);

  const bulkActions = useMemo(() => (declaredBulkActions ?? []).map((action) => {
    const run = () => {
      action.onRun(selectedRows);
      setSelection([]);
    };
    return {
      label: action.label,
      icon: action.icon,
      onRun: () => {
        if (!action.confirm) {
          run();
          return;
        }
        setConfirmation({
          title: action.label,
          message: action.confirm(selectedRows),
          confirmLabel: action.label,
          destructive: action.destructive !== false,
          onConfirm: run,
        });
      },
    };
  }), [declaredBulkActions, selectedRows]);
  const rowSelection = bulkActions.length > 0 ? {ids: selection, onChange: setSelection} : undefined;

  const cardRows = rows.slice(0, state.cardLimit);
  const narrowed = view.query.trim() !== '' || activeFilterCount(view.filters) > 0;

  return (
    <Box sx={asCards ? undefined : {display: 'flex', flexDirection: 'column', height: '100%', minHeight: 0}}>
      {props.header}
      <CollectionToolbar
        title={props.title}
        total={source.total}
        shown={source.matching}
        query={view.query}
        searchLabel={props.searchLabel}
        onQueryChange={(query) => changeView({query})}
        fields={fields}
        rows={source.optionRows}
        filters={view.filters}
        onFiltersChange={(filters) => changeView({filters})}
        sort={view.sort}
        onSortChange={(sort) => changeView({sort})}
        onReload={status.reload}
        onCreate={props.onCreate}
        createLabel={props.createLabel}
        toolbarActions={props.toolbarActions}
        compact={asCards}
      />
      {!asCards && <SelectionBar count={selection.length} actions={bulkActions} compact={false} />}

      {status.error && <Alert severity="error" sx={{mb: 1}}>{status.error}</Alert>}
      {status.loading && <LinearProgress sx={{mb: 1}} />}

      {!status.loading && rows.length === 0 ? (
        <Paper variant="outlined" sx={{p: 4, textAlign: 'center'}}>
          <Typography color="text.secondary">
            {narrowed ? 'Nothing matches the search and filters' : (props.emptyMessage ?? 'Nothing here yet')}
          </Typography>
        </Paper>
      ) : asCards ? (
        <CollectionCards
          rows={cardRows}
          left={source.matching - cardRows.length}
          onShowMore={state.showMore}
          fields={fields}
          getRowId={getRowId}
          rowActions={rowActions}
          onShowDetails={setDetails}
          selection={rowSelection}
        />
      ) : (
        <Box sx={{flexGrow: 1, minHeight: 0, overflow: 'hidden'}}>
          <CollectionTable
            rows={rows}
            fields={fields}
            getRowId={getRowId}
            rowActions={rowActions}
            onShowDetails={setDetails}
            selection={rowSelection}
            loading={status.loading}
            sort={view.sort}
            onSortChange={(sort) => changeView({sort})}
            page={state.tablePage}
            onPageChange={state.setTablePage}
            serverRowCount={source.pagedOnServer ? source.matching : undefined}
          />
        </Box>
      )}
      {asCards && <SelectionBar count={selection.length} actions={bulkActions} compact />}

      <DetailsDialog
        title={details && props.detailsTitle ? props.detailsTitle(details) : props.title}
        row={details}
        fields={fields}
        onClose={() => setDetails(undefined)}
      />
      <ConfirmDialog
        confirmation={confirmation}
        onClose={() => setConfirmation(undefined)}
      />
    </Box>
  );
}
