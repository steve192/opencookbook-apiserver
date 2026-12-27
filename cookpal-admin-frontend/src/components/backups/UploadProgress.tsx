import {Alert, LinearProgress} from '@mui/material';

/** @param props.sent the share sent so far, from 0 to 1 */
export const UploadProgress = (props: {sent: number}) => (
  <Alert severity="info">
    Uploading the backup...
    <LinearProgress variant="determinate" value={props.sent * 100} sx={{mt: 1}} />
  </Alert>
);
