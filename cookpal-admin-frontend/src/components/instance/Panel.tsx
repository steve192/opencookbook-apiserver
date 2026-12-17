import {Paper, Stack, Typography} from '@mui/material';
import {ReactNode} from 'react';

/** A titled box of the Instance screen, with its actions on the right of the title. */
export const Panel = (props: {title: string, actions?: ReactNode, children: ReactNode}) => (
  <Paper variant="outlined" sx={{p: 2}}>
    <Stack direction="row" sx={{alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 1}}>
      <Typography variant="overline" color="text.secondary">{props.title}</Typography>
      {props.actions}
    </Stack>
    {props.children}
  </Paper>
);
