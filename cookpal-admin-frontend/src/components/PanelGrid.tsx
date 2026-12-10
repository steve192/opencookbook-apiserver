import {Box} from '@mui/material';
import {ReactNode} from 'react';

/** The rankings and breakdowns of an overview, side by side where there is room. */
export const PanelGrid = (props: {children: ReactNode}) => (
  <Box sx={{
    display: 'grid',
    gridTemplateColumns: {xs: '1fr', md: 'repeat(2, 1fr)', xl: 'repeat(3, 1fr)'},
    gap: 1.5,
    mb: 2,
    alignItems: 'start',
  }}>
    {props.children}
  </Box>
);
