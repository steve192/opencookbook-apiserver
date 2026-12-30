import {Box, Typography} from '@mui/material';
import {ReactNode} from 'react';

/** One fact of a panel, with what it is on the left. */
export const Row = (props: {label: string, children: ReactNode}) => (
  <Box sx={{display: 'flex', flexWrap: 'wrap', columnGap: 2, alignItems: 'center'}}>
    <Typography variant="body2" color="text.secondary" sx={{width: 170, flexShrink: 0}}>
      {props.label}
    </Typography>
    <Typography variant="body2" component="div" sx={{minWidth: 0, overflowWrap: 'anywhere'}}>
      {props.children}
    </Typography>
  </Box>
);
