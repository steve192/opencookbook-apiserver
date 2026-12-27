import {Dialog, DialogContent, DialogTitle, LinearProgress, Stack, Typography} from '@mui/material';
import {useEffect} from 'react';
import {toast} from 'react-toastify';
import {ApiError, RestoreApi} from '../../api';

const POLL_MILLIS = 2000;

type Outcome = {severity: 'success' | 'info' | 'error', message: string};

/** What became of a restore; undefined while the server is busy, restarting or not reachable. */
const askForOutcome = async (api: RestoreApi, newInstance: boolean): Promise<Outcome | undefined> => {
  try {
    const {running, lastFailure} = await api.overview();
    if (running) {
      return undefined;
    }
    if (lastFailure) {
      return {severity: 'error', message: 'The restore failed and nothing was changed: ' + lastFailure.reason};
    }
    // The setup only answers while there is no administrator.
    return newInstance ?
      {severity: 'info', message: 'The server is back, but it still has no administrator. Try again, or create one.'} :
      {severity: 'success', message: 'The backup is restored.'};
  } catch (cause) {
    // Set up: with the backup, unless another visitor was faster.
    if (newInstance && cause instanceof ApiError && cause.status === 409) {
      return {
        severity: 'info',
        message: 'CookPal is set up. Sign in with an account from the backup. If that doesn\'t work, somebody else ' +
          'finished the setup first.',
      };
    }
    // A restore ends every sign in, but this one may also have run out by itself.
    return cause instanceof ApiError && cause.status === 401 ?
      {
        severity: 'info',
        message: 'The server is back. Sign in again. If the restore failed, the Backups page says why.',
      } :
      undefined;
  }
};

// Stays up until the server answers again: nothing else in the panel works during a restore.
export const RestoreProgress = (props: {api: RestoreApi, newInstance?: boolean, onFinished: () => void}) => {
  const {api, newInstance = false, onFinished} = props;

  useEffect(() => {
    let timer = setTimeout(poll, POLL_MILLIS);
    let stopped = false;

    async function poll() {
      const outcome = await askForOutcome(api, newInstance);
      if (stopped) {
        return;
      }
      if (!outcome) {
        timer = setTimeout(poll, POLL_MILLIS);
        return;
      }
      toast[outcome.severity](outcome.message, {autoClose: false});
      onFinished();
    }

    return () => {
      stopped = true;
      clearTimeout(timer);
    };
  }, [api, newInstance, onFinished]);

  return (
    <Dialog open fullWidth maxWidth="sm">
      <DialogTitle>Restoring the backup</DialogTitle>
      <DialogContent>
        <Stack spacing={2}>
          <LinearProgress />
          <Typography>
            CookPal is offline until the backup is restored and the server has restarted. You will then be asked to
            sign in.
          </Typography>
          <Typography variant="body2" color="text.secondary">
            If your container doesn&apos;t restart by itself, start it by hand.
          </Typography>
        </Stack>
      </DialogContent>
    </Dialog>
  );
};
