import {Box, LinearProgress, Stack, Typography} from '@mui/material';
import {Count} from '../api';
import {StatPanel} from './StatPanel';

/** Counts, or sizes through format, in the order given, each with a bar against the largest. */
export const CountList = (props: {
  title: string,
  hint?: string,
  counts: Count[],
  labelOf?: (key: string) => string,
  format?: (count: number) => string,
}) => {
  const largest = Math.max(1, ...props.counts.map((count) => count.count));
  const format = props.format ?? String;
  return (
    <StatPanel title={props.title} hint={props.hint} empty={props.counts.length === 0}>
      <Stack spacing={0.75} sx={{mt: 1}}>
        {props.counts.map((count) => {
          const label = props.labelOf ? props.labelOf(count.key) : count.key;
          return (
            <Box key={count.key}>
              <Box sx={{display: 'flex', justifyContent: 'space-between', gap: 1}}>
                <Typography variant="body2" noWrap title={label}>{label}</Typography>
                <Typography variant="body2" color="text.secondary">{format(count.count)}</Typography>
              </Box>
              <LinearProgress
                variant="determinate"
                value={count.count / largest * 100}
                sx={{height: 6, borderRadius: 3}}
              />
            </Box>
          );
        })}
      </Stack>
    </StatPanel>
  );
};
