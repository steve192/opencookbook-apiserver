import {Box, LinearProgress, Paper, Stack, Typography} from '@mui/material';
import {Count} from '../api';

/** Counts in the order given, each with a bar against the largest. */
export const CountList = (props: {
  title: string,
  hint?: string,
  counts: Count[],
  labelOf?: (key: string) => string,
}) => {
  const largest = Math.max(1, ...props.counts.map((count) => count.count));
  return (
    <Paper variant="outlined" sx={{p: 2}}>
      <Typography variant="subtitle2">{props.title}</Typography>
      {props.hint && <Typography variant="caption" color="text.secondary">{props.hint}</Typography>}
      {props.counts.length === 0 ? (
        <Typography variant="body2" color="text.secondary" sx={{mt: 1}}>Nothing yet</Typography>
      ) : (
        <Stack spacing={0.75} sx={{mt: 1}}>
          {props.counts.map((count) => {
            const label = props.labelOf ? props.labelOf(count.key) : count.key;
            return (
              <Box key={count.key}>
                <Box sx={{display: 'flex', justifyContent: 'space-between', gap: 1}}>
                  <Typography variant="body2" noWrap title={label}>{label}</Typography>
                  <Typography variant="body2" color="text.secondary">{count.count}</Typography>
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
      )}
    </Paper>
  );
};
