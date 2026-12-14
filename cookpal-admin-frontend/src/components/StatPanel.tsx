import {Paper, Typography} from '@mui/material';
import {ReactNode} from 'react';

/** A titled statistics panel, saying so when there is nothing to show. */
export const StatPanel = (props: {title: string, hint?: string, empty: boolean, children: ReactNode}) => (
  <Paper variant="outlined" sx={{p: 2}}>
    <Typography variant="subtitle2">{props.title}</Typography>
    {props.hint && <Typography variant="caption" color="text.secondary">{props.hint}</Typography>}
    {props.empty ? (
      <Typography variant="body2" color="text.secondary" sx={{mt: 1}}>Nothing yet</Typography>
    ) : props.children}
  </Paper>
);
