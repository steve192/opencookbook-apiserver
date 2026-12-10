import {MenuItem, Stack, TextField} from '@mui/material';
import {choicesOf} from './fieldValues';
import {FieldDefinition, Filters} from './types';

const ANY = '';

// One select per filterable field: several values of an options field, one period of a recency field.
// A multiple select hands over an array where its type says string (MUI's documented pattern).
const selectedValues = (value: string | string[]) => typeof value === 'string' ? value.split(',') : value;

export function FilterControls<T>(props: {
  fields: FieldDefinition<T>[],
  rows: T[],
  filters: Filters,
  onChange: (filters: Filters) => void,
  stacked?: boolean,
}) {
  const set = (key: string, chosen: string[]) => props.onChange({...props.filters, [key]: chosen});

  return (
    <Stack direction={props.stacked ? 'column' : 'row'} spacing={1} useFlexGap sx={{flexWrap: 'wrap'}}>
      {props.fields.filter((field) => field.filter).map((field) => {
        const choices = choicesOf(field, props.rows);
        const chosen = props.filters[field.key] ?? [];
        const labelOf = (value: string) => choices.find((choice) => choice.value === value)?.label ?? value;
        return field.filter === 'recency' ? (
          <TextField
            key={field.key}
            select
            size="small"
            label={field.label}
            value={chosen[0] ?? ANY}
            onChange={(event) => set(field.key, event.target.value === ANY ? [] : [event.target.value])}
            sx={{minWidth: 170}}
          >
            <MenuItem value={ANY}>Any time</MenuItem>
            {choices.map((choice) => <MenuItem key={choice.value} value={choice.value}>{choice.label}</MenuItem>)}
          </TextField>
        ) : (
          <TextField
            key={field.key}
            select
            size="small"
            label={field.label}
            value={chosen}
            onChange={(event) => set(field.key, selectedValues(event.target.value))}
            sx={{minWidth: 170, maxWidth: {sm: 260}}}
            slotProps={{
              select: {
                multiple: true,
                renderValue: (selected) => (selected as string[]).map(labelOf).join(', '),
              },
            }}
          >
            {choices.map((choice) => <MenuItem key={choice.value} value={choice.value}>{choice.label}</MenuItem>)}
          </TextField>
        );
      })}
    </Stack>
  );
}
