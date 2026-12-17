import {Box, IconButton, Tooltip, useMediaQuery, useTheme} from '@mui/material';
import {DataGrid, GridColDef, GridRowSelectionModel, GridSortModel, GridValidRowModel} from '@mui/x-data-grid';
import InfoOutlinedIcon from '@mui/icons-material/InfoOutlined';
import {useEffect, useMemo, useState} from 'react';
import {formatFieldValue, importanceOf, valueOf} from './fieldValues';
import {FieldDefinition, RowAction, RowId, Selection, SortOrder} from './types';

interface Page {
  page: number;
  pageSize: number;
}

// The rows come narrowed and sorted; the grid shows them and reports what the reader asks for.
export function CollectionTable<T extends GridValidRowModel>(props: {
  rows: T[],
  fields: FieldDefinition<T>[],
  getRowId: (row: T) => RowId,
  rowActions: RowAction<T>[],
  onShowDetails: (row: T) => void,
  selection?: Selection,
  loading: boolean,
  sort: SortOrder,
  onSortChange: (sort: SortOrder) => void,
  page: Page,
  onPageChange: (page: Page) => void,
  /** Set for a list paged on the server: how many rows match in all. */
  serverRowCount?: number,
}) {
  const theme = useTheme();
  const roomForEverything = useMediaQuery(theme.breakpoints.up('lg'));
  const {fields, rowActions, onShowDetails, getRowId, selection} = props;

  const columns = useMemo<GridColDef<T>[]>(() => {
    const fieldColumns = fields
        .filter((field) => importanceOf(field) !== 'reference')
        .map((field): GridColDef<T> => ({
          field: field.key,
          headerName: field.label,
          minWidth: field.width ?? 140,
          flex: 1,
          type: columnTypeOf(field),
          sortable: field.sortable !== false,
          valueGetter: (_value, row) => valueOf(field, row),
          // A rendered cell is a block of its own; centered like the plain text beside it.
          renderCell: field.render ?
            (params) => (
              <Box sx={{height: '100%', display: 'flex', alignItems: 'center', minWidth: 0}}>
                {field.render?.(params.row)}
              </Box>
            ) :
            undefined,
          valueFormatter: field.kind === 'date' || field.kind === 'datetime' ?
            (value) => formatFieldValue(field.kind, value) :
            undefined,
        }));

    return [...fieldColumns, {
      field: '__actions',
      headerName: 'Actions',
      sortable: false,
      filterable: false,
      disableExport: true,
      minWidth: 60 + rowActions.length * 44,
      renderCell: (params) => (
        <Box>
          <Tooltip title="Details">
            <IconButton size="small" onClick={() => onShowDetails(params.row)} aria-label="Details">
              <InfoOutlinedIcon fontSize="small" />
            </IconButton>
          </Tooltip>
          {rowActions
              .filter((action) => !action.hidden?.(params.row))
              .map((action) => (
                <Tooltip title={action.label} key={action.label}>
                  <IconButton
                    size="small"
                    color={action.color ?? 'default'}
                    onClick={() => action.onRun(params.row)}
                    aria-label={action.label}
                  >
                    {action.icon}
                  </IconButton>
                </Tooltip>
              ))}
        </Box>
      ),
    }];
  }, [fields, rowActions, onShowDetails]);

  // Secondary fields start hidden on a narrow screen; the column chooser has the last word.
  const defaultVisibility = useMemo(() => {
    if (roomForEverything) {
      return {};
    }
    return Object.fromEntries(fields
        .filter((field) => importanceOf(field) === 'secondary')
        .map((field) => [field.key, false]));
  }, [fields, roomForEverything]);

  const [columnVisibility, setColumnVisibility] = useState(defaultVisibility);
  useEffect(() => setColumnVisibility(defaultVisibility), [defaultVisibility]);

  // The grid compares the sort model by identity: a new array is a new sort, which resets the page.
  const {key: sortKey, descending} = props.sort;
  const sortModel = useMemo<GridSortModel>(
      () => [{field: sortKey, sort: descending ? 'desc' : 'asc'}], [sortKey, descending]);

  // The grid reports a selection either as the ids it holds or, once everything is selected,
  // as the ids it leaves out. Callers of this component only ever see what is selected.
  const selectedIds = (model: GridRowSelectionModel): RowId[] => {
    if (model.type === 'exclude') {
      return props.rows.map(getRowId).filter((id) => !model.ids.has(id));
    }
    return [...model.ids];
  };

  return (
    <DataGrid
      rows={props.rows}
      columns={columns}
      getRowId={(row) => getRowId(row as T)}
      loading={props.loading}
      columnVisibilityModel={columnVisibility}
      onColumnVisibilityModelChange={setColumnVisibility}
      showToolbar
      slotProps={{toolbar: {showQuickFilter: false, printOptions: {disableToolbarButton: true}}}}
      disableColumnFilter
      sortingMode="server"
      sortingOrder={['asc', 'desc']}
      sortModel={sortModel}
      onSortModelChange={(model) => model[0] &&
        props.onSortChange({key: model[0].field, descending: model[0].sort === 'desc'})}
      paginationMode={props.serverRowCount === undefined ? 'client' : 'server'}
      rowCount={props.serverRowCount}
      paginationModel={props.page}
      onPaginationModelChange={props.onPageChange}
      pageSizeOptions={[25, 50, 100]}
      checkboxSelection={!!selection}
      rowSelectionModel={selection && {type: 'include', ids: new Set(selection.ids)}}
      onRowSelectionModelChange={(model) => selection?.onChange(selectedIds(model))}
      disableRowSelectionOnClick
      onRowDoubleClick={(params) => onShowDetails(params.row)}
      sx={{'minHeight': 300, '& .MuiDataGrid-cell:focus': {outline: 'none'}}}
    />
  );
}

function columnTypeOf<T>(field: FieldDefinition<T>) {
  switch (field.kind) {
    case 'number':
      return 'number';
    case 'boolean':
      return 'boolean';
    default:
      return 'string';
  }
}
