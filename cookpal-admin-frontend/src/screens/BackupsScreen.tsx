import DeleteIcon from '@mui/icons-material/Delete';
import DownloadIcon from '@mui/icons-material/Download';
import RestoreIcon from '@mui/icons-material/Restore';
import UploadIcon from '@mui/icons-material/Upload';
import {Alert, LinearProgress, Stack, Typography} from '@mui/material';
import {ChangeEvent, useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {toast} from 'react-toastify';
import {Backup, BackupContent, BackupsApi, BackupsOverview, User, UsersApi} from '../api';
import {AutomaticBackups} from '../components/backups/AutomaticBackups';
import {CONTENT_OPTIONS, contentLabel, PASSWORD_HINT} from '../components/backups/contents';
import {RestoreProgress} from '../components/backups/RestoreProgress';
import {formatBytes} from '../components/bytes';
import {CollectionScreen} from '../components/collection/CollectionScreen';
import {formatFieldValue} from '../components/collection/fieldValues';
import {FieldDefinition, RowAction} from '../components/collection/types';
import {wordsOf} from '../components/enumLabels';
import {EntityFormDialog} from '../components/form/EntityFormDialog';
import {FormFieldDefinition} from '../components/form/types';
import {saveFile} from '../components/saveFile';
import {useActionRunner} from '../hooks/useActionRunner';
import {useAsyncData, useCollection} from '../hooks/useAsyncData';

interface BackupForm {
  content: BackupContent;
  userId: string;
  encrypted: boolean;
  password: string;
}

interface RestoreForm {
  password: string;
  confirmation: string;
}

const POLL_MILLIS = 2000;
const CONFIRMATION = 'restore';

const loadOverview = () => BackupsApi.overview();

const fieldsFor = (users: User[]): FieldDefinition<Backup>[] => [
  {key: 'createdAt', label: 'Created', kind: 'datetime', width: 180},
  {
    key: 'content',
    label: 'Content',
    width: 260,
    value: (backup) => backup.userId === null ?
      contentLabel(backup.content) :
      'Data of ' + (users.find((user) => user.userId === backup.userId)?.emailAddress ?? 'user ' + backup.userId),
  },
  {key: 'origin', label: 'Taken', width: 120, filter: 'options', value: (backup) => wordsOf(backup.origin)},
  {
    key: 'bytes',
    label: 'Size',
    kind: 'number',
    width: 110,
    render: (backup) => <Typography variant="body2">{formatBytes(backup.bytes)}</Typography>,
  },
  {key: 'encrypted', label: 'Encrypted', kind: 'boolean', width: 110},
  {key: 'appVersion', label: 'CookPal version', importance: 'reference'},
  {key: 'schemaVersion', label: 'Database version', importance: 'reference'},
  {key: 'id', label: 'File', importance: 'reference'},
];

const formFieldsFor = (users: User[]): FormFieldDefinition<BackupForm>[] => [
  {name: 'content', label: 'What to back up', type: 'select', options: CONTENT_OPTIONS},
  {
    name: 'userId',
    label: 'User',
    type: 'select',
    required: true,
    visible: (form) => form.content === 'USER_DATA',
    options: users.map((user) => ({value: String(user.userId), label: user.emailAddress})),
    helperText: 'Everything stored about this person, for example to answer a GDPR request. ' +
      'It can\'t be restored and is deleted from the server after 24 hours.',
  },
  {name: 'encrypted', label: 'Encrypt with a password', type: 'switch'},
  {name: 'password', label: 'Password', type: 'password', required: true, visible: (form) => form.encrypted,
    helperText: PASSWORD_HINT + ' Open the file with 7-Zip, WinRAR or Keka.'},
];

const restoreFieldsFor = (backup?: Backup): FormFieldDefinition<RestoreForm>[] => [
  {name: 'password', label: 'Password of the backup', type: 'password', required: true,
    visible: () => backup?.encrypted ?? false},
  {name: 'confirmation', label: 'Type "' + CONFIRMATION + '" to confirm', type: 'text', required: true},
];

export const BackupsScreen = () => {
  const overview = useAsyncData<BackupsOverview | undefined>(loadOverview, undefined);
  const {data, reload} = overview;
  const users = useCollection(UsersApi.getAll);
  const runner = useActionRunner(reload);
  const [creating, setCreating] = useState(false);
  const [restoring, setRestoring] = useState<Backup>();
  const [waiting, setWaiting] = useState(false);
  const [uploaded, setUploaded] = useState<number>();
  const filePicker = useRef<HTMLInputElement>(null);

  // Depends on the answer itself, so each one that still says "running" asks again.
  useEffect(() => {
    if (!data?.running || waiting) {
      return undefined;
    }
    const timer = setTimeout(reload, POLL_MILLIS);
    return () => clearTimeout(timer);
  }, [data, reload, waiting]);

  const finishRestore = useCallback(() => {
    setWaiting(false);
    reload();
  }, [reload]);

  const upload = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (file) {
      await runner.run('Uploaded ' + file.name, () => BackupsApi.upload(file, setUploaded));
      setUploaded(undefined);
    }
  };

  const fields = useMemo(() => fieldsFor(users.data), [users.data]);
  const rowActions = useMemo<RowAction<Backup>[]>(() => [
    {
      label: 'Download',
      icon: <DownloadIcon fontSize="small" />,
      onRun: (backup) => runner.run('Downloaded the backup',
          async () => saveFile(backup.id + '.zip', await BackupsApi.download(backup.id))),
    },
    {
      label: 'Restore',
      icon: <RestoreIcon fontSize="small" />,
      hidden: (backup) => backup.content === 'USER_DATA',
      onRun: setRestoring,
    },
    {
      label: 'Delete',
      icon: <DeleteIcon fontSize="small" />,
      color: 'error',
      confirm: (backup) => 'Delete the backup of ' + formatFieldValue('datetime', backup.createdAt) +
        '? This cannot be undone.',
      onRun: (backup) => runner.run('Deleted the backup', () => BackupsApi.delete(backup.id)),
    },
  ], [runner]);

  return (
    <>
      <CollectionScreen
        title="Backups"
        fields={fields}
        // Quiet while it asks again and again for a running backup.
        data={{...overview, data: data?.backups ?? [], loading: overview.loading && !data}}
        getRowId={(backup) => backup.id}
        detailsTitle={(backup) => 'Backup of ' + formatFieldValue('datetime', backup.createdAt)}
        defaultSort={{key: 'createdAt', descending: true}}
        header={
          <Stack spacing={1.5} sx={{mb: 2}}>
            {data?.lostWithContainer && (
              <Alert severity="warning">
                The backup folder isn&apos;t mounted, so backups are lost when the container is updated. Add
                BACKUP_DIR and its volume from the current compose file, or download the backups you want to keep.
              </Alert>
            )}
            {data?.lastFailure && (
              <Alert severity="error">
                {wordsOf(data.lastFailure.kind)} of {formatFieldValue('datetime', data.lastFailure.startedAt)} failed:{' '}
                {data.lastFailure.reason}
              </Alert>
            )}
            <AutomaticBackups />
            {data?.running?.kind === 'BACKUP' && (
              <Alert severity="info">
                Taking a backup...
                <LinearProgress sx={{mt: 1}} />
              </Alert>
            )}
            {uploaded !== undefined && (
              <Alert severity="info">
                Uploading the backup...
                <LinearProgress variant="determinate" value={uploaded * 100} sx={{mt: 1}} />
              </Alert>
            )}
          </Stack>
        }
        rowActions={rowActions}
        onCreate={() => setCreating(true)}
        createLabel="Back up"
        toolbarActions={[{label: 'Upload', icon: <UploadIcon />, onRun: () => filePicker.current?.click()}]}
        emptyMessage="No backups yet"
      />
      <input ref={filePicker} type="file" accept=".zip" hidden onChange={upload} />

      <EntityFormDialog<BackupForm>
        open={creating}
        title="Back up now"
        fields={formFieldsFor(users.data)}
        initialValues={{content: 'DATABASE_AND_IMAGES', userId: '', encrypted: false, password: ''}}
        submitLabel="Back up"
        onClose={() => setCreating(false)}
        onSubmit={async ({content, userId, encrypted, password: typed}) => {
          const password = encrypted ? typed : null;
          const started = await runner.run('Started the backup', () => content === 'USER_DATA' ?
            BackupsApi.exportUserData(Number(userId), password) :
            BackupsApi.take(content, password));
          if (started) {
            setCreating(false);
          }
        }}
      />

      <EntityFormDialog<RestoreForm>
        open={!!restoring}
        title="Restore this backup?"
        intro={
          <Alert severity="warning">
            Everything on this server is replaced with the state
            of {formatFieldValue('datetime', restoring?.createdAt)}. Whatever was added since is gone
            {restoring?.content === 'DATABASE' ? ', and recipes may miss images deleted since' : ''}. Everybody is
            signed out and the server restarts. Only restore files you trust.
          </Alert>
        }
        fields={restoreFieldsFor(restoring)}
        initialValues={{password: '', confirmation: ''}}
        submitLabel="Restore"
        onClose={() => setRestoring(undefined)}
        onSubmit={async (values) => {
          if (values.confirmation.trim().toLowerCase() !== CONFIRMATION) {
            toast.error('Type "' + CONFIRMATION + '" to confirm');
            return;
          }
          const started = await runner.run('Started the restore',
              () => BackupsApi.restore(restoring!.id, values.password || null));
          if (started) {
            setRestoring(undefined);
            setWaiting(true);
          }
        }}
      />
      {waiting && <RestoreProgress onFinished={finishRestore} />}
    </>
  );
};
