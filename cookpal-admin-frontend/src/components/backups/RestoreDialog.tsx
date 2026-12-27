import {Alert, Stack} from '@mui/material';
import {toast} from 'react-toastify';
import {Backup, RestoreApi} from '../../api';
import {ActionRunner} from '../../hooks/useActionRunner';
import {formatFieldValue} from '../collection/fieldValues';
import {EntityFormDialog} from '../form/EntityFormDialog';
import {FormFieldDefinition} from '../form/types';

interface RestoreForm {
  password: string;
  confirmation: string;
}

const CONFIRMATION = 'restore';

const consequences = (backup: Backup, newInstance: boolean) => {
  const date = formatFieldValue('datetime', backup.createdAt);
  const withoutImages = backup.content === 'DATABASE';
  return newInstance ?
    `CookPal starts with everything from ${date}, and you sign in with an account from back then. ` +
      'Anything already on this server is replaced. ' +
      (withoutImages ? 'This backup has no images, so recipes only keep those still on this server. ' : '') :
    `Everything on this server is replaced with the state of ${date}. Whatever was added since is gone` +
      (withoutImages ? ', and recipes may miss images deleted since' : '') +
      '. Everybody is signed out and the server restarts. ';
};

const fieldsFor = (backup: Backup | undefined, newInstance: boolean): FormFieldDefinition<RestoreForm>[] => [
  {name: 'password', label: 'Password of the backup', type: 'password', required: true,
    visible: () => backup?.encrypted ?? false},
  {name: 'confirmation', label: 'Type "' + CONFIRMATION + '" to confirm', type: 'text', required: true,
    visible: () => !newInstance},
];

// Asks before a backup replaces the data; without the typing on a new instance.
export const RestoreDialog = (props: {
  /** Undefined keeps it closed. */
  backup?: Backup,
  newInstance?: boolean,
  api: RestoreApi,
  runner: ActionRunner,
  onStarted: () => void,
  onClose: () => void,
}) => {
  const {backup, api, runner, newInstance = false} = props;

  const restore = async (values: RestoreForm) => {
    if (!newInstance && values.confirmation.trim().toLowerCase() !== CONFIRMATION) {
      toast.error('Type "' + CONFIRMATION + '" to confirm');
      return;
    }
    if (await runner.run('Started the restore', () => api.restore(backup!.id, values.password || null))) {
      props.onStarted();
    }
  };

  return (
    <EntityFormDialog<RestoreForm>
      open={!!backup}
      title="Restore this backup?"
      intro={backup && (
        <Stack spacing={1.5}>
          <Alert severity={newInstance ? 'info' : 'warning'}>
            {consequences(backup, newInstance)}Only restore files you trust.
          </Alert>
          {backup.olderDatabase && (
            <Alert severity="warning">
              This backup is from an older version of CookPal
              {backup.appVersion ? ' (' + backup.appVersion + ')' : ''}. Its data is updated to the current version
              during the restore. If that fails, CookPal puts the current data back. The safest way is to restore
              it with the version that made it and update afterwards.
            </Alert>
          )}
        </Stack>
      )}
      fields={fieldsFor(backup, newInstance)}
      initialValues={{password: '', confirmation: ''}}
      submitLabel="Restore"
      onClose={props.onClose}
      onSubmit={restore}
    />
  );
};
