import {Alert, Box, Button, List, ListItemButton, ListItemText, Stack, Typography} from '@mui/material';
import {useCallback, useState} from 'react';
import {Backup, BackupsOverview, SetupBackupsApi} from '../../api';
import {useActionRunner} from '../../hooks/useActionRunner';
import {useAsyncData} from '../../hooks/useAsyncData';
import {formatBytes} from '../bytes';
import {CenteredPage} from '../CenteredPage';
import {formatFieldValue} from '../collection/fieldValues';
import {contentLabel} from './contents';
import {RestoreDialog} from './RestoreDialog';
import {RestoreProgress} from './RestoreProgress';
import {UploadProgress} from './UploadProgress';
import {useBackupUpload} from './useBackupUpload';

// The other way to set an instance up: with a backup, whose administrators come along.
export const RestoreOnSetup = (props: {
  /** Reads the instance again: it may be set up by now, also by another visitor. */
  reloadInstance: () => void,
  onBack: () => void,
}) => {
  const {reloadInstance} = props;
  const {data, error, reload} = useAsyncData<BackupsOverview | undefined>(SetupBackupsApi.overview, undefined);
  const reloadAll = useCallback(() => {
    reload();
    reloadInstance();
  }, [reload, reloadInstance]);
  const runner = useActionRunner(reloadAll);
  const [chosen, setChosen] = useState<Backup>();
  const [waiting, setWaiting] = useState(false);
  const {sent, pick, input} = useBackupUpload(SetupBackupsApi, runner, setChosen);
  const stored = data?.backups ?? [];

  const finishRestore = useCallback(() => {
    setWaiting(false);
    reloadAll();
  }, [reloadAll]);

  return (
    <CenteredPage width="xs">
      <Stack spacing={2}>
        <Box>
          <Typography variant="h5" component="h1">Restore a backup</Typography>
          <Typography variant="body2" color="text.secondary">
            Moving to a new server or starting over? Bring everything back from a backup. You don&apos;t need to
            create an administrator, the accounts are in there too.
          </Typography>
        </Box>
        {error && <Alert severity="error">{error}</Alert>}
        {data?.lastFailure?.kind === 'RESTORE' && (
          <Alert severity="error">The restore failed: {data.lastFailure.reason}</Alert>
        )}
        {sent === undefined ?
          <Button variant="contained" size="large" onClick={pick}>Choose a backup file</Button> :
          <UploadProgress sent={sent} />}
        {input}
        {stored.length > 0 && (
          <Box>
            <Typography variant="subtitle2">Already on this server</Typography>
            <List dense disablePadding>
              {stored.map((backup) => (
                <ListItemButton key={backup.id} onClick={() => setChosen(backup)} disabled={sent !== undefined}>
                  <ListItemText
                    primary={formatFieldValue('datetime', backup.createdAt)}
                    secondary={contentLabel(backup.content) + ', ' + formatBytes(backup.bytes)}
                  />
                </ListItemButton>
              ))}
            </List>
          </Box>
        )}
        <Button onClick={props.onBack} disabled={sent !== undefined}>Back</Button>
      </Stack>
      <RestoreDialog
        backup={chosen}
        newInstance
        api={SetupBackupsApi}
        runner={runner}
        onStarted={() => {
          setChosen(undefined);
          setWaiting(true);
        }}
        onClose={() => setChosen(undefined)}
      />
      {waiting && <RestoreProgress api={SetupBackupsApi} newInstance onFinished={finishRestore} />}
    </CenteredPage>
  );
};
