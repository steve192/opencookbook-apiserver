import {Box, Stack} from '@mui/material';
import {Downloads} from '../components/instance/Downloads';
import {InstanceDetails} from '../components/instance/InstanceDetails';
import {StorageUsage} from '../components/instance/StorageUsage';

export const InstanceScreen = () => (
  <Box sx={{overflow: 'auto', minHeight: 0}}>
    <Stack spacing={1.5}>
      <InstanceDetails />
      <Downloads />
      <StorageUsage />
    </Stack>
  </Box>
);
