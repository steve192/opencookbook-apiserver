import {Box, Paper, Typography} from '@mui/material';

export interface Stat {
  label: string;
  value?: number | string;
  color?: string;
  /** What is counted and over which period, where the label cannot say it. */
  hint?: string;
}

export const StatTiles = (props: {stats: Stat[], title?: string}) => (
  <Box sx={{mb: 2}}>
    {props.title && <Typography variant="overline" color="text.secondary">{props.title}</Typography>}
    <Box sx={{
      display: 'grid',
      gridTemplateColumns: {xs: 'repeat(2, 1fr)', sm: 'repeat(auto-fit, minmax(160px, 1fr))'},
      gap: 1.5,
    }}>
      {props.stats.map((stat) => (
        <Paper key={stat.label} variant="outlined" sx={{px: 2, py: 1.5}}>
          <Typography variant="h5" color={stat.color}>{stat.value ?? '-'}</Typography>
          <Typography variant="body2" color="text.secondary" noWrap title={stat.label}>{stat.label}</Typography>
          {stat.hint && <Typography variant="caption" color="text.disabled">{stat.hint}</Typography>}
        </Paper>
      ))}
    </Box>
  </Box>
);
