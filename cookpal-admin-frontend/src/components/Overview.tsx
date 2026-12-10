import {Alert, Box, LinearProgress} from '@mui/material';
import {ReactNode} from 'react';
import {AsyncData} from '../hooks/useAsyncData';

/** A statistics tab: its figures once they are loaded, with the load's progress and error. */
export function Overview<T>(props: {data: AsyncData<T | undefined>, children: (data: T) => ReactNode}) {
  return (
    <Box>
      {props.data.error && <Alert severity="error" sx={{mb: 1}}>{props.data.error}</Alert>}
      {props.data.loading && <LinearProgress sx={{mb: 1}} />}
      {props.data.data && props.children(props.data.data)}
    </Box>
  );
}
