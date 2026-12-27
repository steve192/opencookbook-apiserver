import {ChangeEvent, useRef, useState} from 'react';
import {Backup, RestoreApi} from '../../api';
import {ActionRunner} from '../../hooks/useActionRunner';

/** Lets the user pick a backup file and sends it to the server. The input has to be rendered. */
export const useBackupUpload = (api: RestoreApi, runner: ActionRunner, onUploaded?: (backup: Backup) => void) => {
  const [sent, setSent] = useState<number>();
  const picker = useRef<HTMLInputElement>(null);

  const upload = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (file) {
      await runner.run('Uploaded ' + file.name, async () => onUploaded?.(await api.upload(file, setSent)));
      setSent(undefined);
    }
  };

  return {
    /** The share sent so far, from 0 to 1; undefined while nothing is sent. */
    sent,
    pick: () => picker.current?.click(),
    input: <input ref={picker} type="file" accept=".zip" hidden onChange={upload} />,
  };
};
