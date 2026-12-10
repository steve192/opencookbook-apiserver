import AddIcon from '@mui/icons-material/Add';
import FilterListIcon from '@mui/icons-material/FilterList';
import RefreshIcon from '@mui/icons-material/Refresh';
import SearchIcon from '@mui/icons-material/Search';
import SwapVertIcon from '@mui/icons-material/SwapVert';
import {
  Badge, Box, Button, Chip, Drawer, IconButton, InputAdornment, MenuItem, Stack, TextField, Tooltip, Typography,
} from '@mui/material';
import {ReactNode, useState} from 'react';
import {belowAppBar, useAppBarHidden} from '../../navigation/appBar';
import {activeFilterCount, importanceOf} from './fieldValues';
import {FilterControls} from './FilterControls';
import {FieldDefinition, Filters, SortOrder} from './types';

interface ToolbarAction {
  label: string;
  icon: ReactNode;
  onRun: () => void;
}

export function CollectionToolbar<T>(props: {
  title: string,
  total: number,
  shown: number,
  query: string,
  onQueryChange: (query: string) => void,
  fields: FieldDefinition<T>[],
  rows: T[],
  filters: Filters,
  onFiltersChange: (filters: Filters) => void,
  sort: SortOrder,
  onSortChange: (sort: SortOrder) => void,
  onReload: () => void,
  searchLabel?: string,
  onCreate?: () => void,
  createLabel?: string,
  toolbarActions?: ToolbarAction[],
  /** On a phone: sticks below the app bar, filters and sort in a bottom sheet. */
  compact: boolean,
}) {
  const [sheetOpen, setSheetOpen] = useState(false);
  const appBarHidden = useAppBarHidden();
  const filterable = props.fields.some((field) => field.filter);
  const activeFilters = activeFilterCount(props.filters);
  const clearFilters = () => props.onFiltersChange({});

  const search = (
    <TextField
      size="small"
      placeholder={props.searchLabel ?? 'Search'}
      value={props.query}
      onChange={(event) => props.onQueryChange(event.target.value)}
      sx={{width: {xs: '100%', sm: 260}}}
      slotProps={{
        input: {
          startAdornment: <InputAdornment position="start"><SearchIcon fontSize="small" /></InputAdornment>,
        },
      }}
    />
  );

  const filters = (stacked: boolean) => (
    <FilterControls
      fields={props.fields}
      rows={props.rows}
      filters={props.filters}
      onChange={props.onFiltersChange}
      stacked={stacked}
    />
  );

  return (
    <Box sx={props.compact ? (theme) => ({
      position: 'sticky',
      ...(appBarHidden ? {top: 0} : belowAppBar(theme)),
      transition: 'top 225ms',
      zIndex: 2,
      bgcolor: 'background.default',
      // Edge to edge over the page padding, so rows scrolling underneath do not show at the sides.
      mx: {xs: -1.5, sm: -3},
      px: {xs: 1.5, sm: 3},
      pt: 1,
      pb: 1,
      mb: 0.5,
    }) : {mb: 1.5}}>
      <Stack direction="row" spacing={1} sx={{alignItems: 'center', mb: 1}}>
        <Stack direction="row" spacing={1} sx={{alignItems: 'center', flexGrow: 1, minWidth: 0}}>
          <Typography variant="h6" noWrap>{props.title}</Typography>
          <Chip size="small" label={props.shown === props.total ? props.total : props.shown + ' of ' + props.total} />
        </Stack>
        {!props.compact && search}
        {(props.toolbarActions ?? []).map((action) => (
          <Button key={action.label} size="small" startIcon={action.icon} onClick={action.onRun}>
            {action.label}
          </Button>
        ))}
        <Tooltip title="Reload">
          <IconButton onClick={props.onReload} aria-label="Reload"><RefreshIcon /></IconButton>
        </Tooltip>
        {props.onCreate && (
          <Button variant="contained" startIcon={<AddIcon />} onClick={props.onCreate}>
            {props.createLabel ?? 'Add'}
          </Button>
        )}
      </Stack>

      {props.compact ? (
        <Stack direction="row" spacing={1} sx={{alignItems: 'center'}}>
          {search}
          <Tooltip title="Filter and sort">
            <IconButton onClick={() => setSheetOpen(true)} aria-label="Filter and sort">
              <Badge badgeContent={activeFilters} color="primary"><FilterListIcon /></Badge>
            </IconButton>
          </Tooltip>
        </Stack>
      ) : filterable && (
        <Stack direction="row" spacing={1} sx={{alignItems: 'center'}}>
          {filters(false)}
          {activeFilters > 0 && <Button size="small" onClick={clearFilters}>Clear filters</Button>}
        </Stack>
      )}

      <Drawer anchor="bottom" open={props.compact && sheetOpen} onClose={() => setSheetOpen(false)}>
        <Stack spacing={2} sx={{p: 2}}>
          <Typography variant="subtitle1">Filter and sort</Typography>
          <Stack direction="row" spacing={0.5} sx={{alignItems: 'center'}}>
            <TextField
              select
              size="small"
              label="Sort by"
              value={props.sort.key}
              onChange={(event) => props.onSortChange({...props.sort, key: event.target.value})}
              sx={{flexGrow: 1}}
            >
              {props.fields
                  .filter((field) => importanceOf(field) !== 'reference' && field.sortable !== false)
                  .map((field) => <MenuItem key={field.key} value={field.key}>{field.label}</MenuItem>)}
            </TextField>
            <Tooltip title={props.sort.descending ? 'Descending' : 'Ascending'}>
              <IconButton
                onClick={() => props.onSortChange({...props.sort, descending: !props.sort.descending})}
                aria-label="Reverse the order"
              >
                <SwapVertIcon />
              </IconButton>
            </Tooltip>
          </Stack>
          {filterable && filters(true)}
          <Stack direction="row" spacing={1} sx={{justifyContent: 'flex-end'}}>
            {activeFilters > 0 && <Button onClick={clearFilters}>Clear filters</Button>}
            <Button variant="contained" onClick={() => setSheetOpen(false)}>Done</Button>
          </Stack>
        </Stack>
      </Drawer>
    </Box>
  );
}

/** What can be done with the selected rows: under the toolbar on a desktop, at the bottom of a phone. */
export const SelectionBar = (props: {count: number, actions: ToolbarAction[], compact: boolean}) => (
  props.count === 0 ? null : (
    <Stack
      direction="row"
      spacing={1}
      sx={{
        alignItems: 'center',
        p: 1,
        mb: props.compact ? 0 : 1.5,
        borderRadius: 1,
        bgcolor: props.compact ? 'background.paper' : 'action.selected',
        flexWrap: 'wrap',
        ...(props.compact && {position: 'sticky', bottom: 0, zIndex: 2, boxShadow: 3}),
      }}
    >
      <Typography variant="body2" sx={{mr: 1}}>{props.count} selected</Typography>
      {props.actions.map((action) => (
        <Button key={action.label} size="small" startIcon={action.icon} onClick={action.onRun}>
          {action.label}
        </Button>
      ))}
    </Stack>
  )
);
