import EditIcon from '@mui/icons-material/Edit';
import {Alert, Button, Typography} from '@mui/material';
import {useState} from 'react';
import {BackupRhythm, BackupSettings, BackupsApi, DayOfWeek, InstanceBackupContent} from '../../api';
import {useActionRunner} from '../../hooks/useActionRunner';
import {useAsyncData} from '../../hooks/useAsyncData';
import {wordsOf} from '../enumLabels';
import {EntityFormDialog} from '../form/EntityFormDialog';
import {FormFieldDefinition} from '../form/types';
import {Panel} from '../instance/Panel';
import {contentLabel, INSTANCE_CONTENT_OPTIONS, PASSWORD_HINT} from './contents';

interface ScheduleForm {
  rhythm: BackupRhythm;
  dayOfWeek: DayOfWeek;
  timeOfDay: string;
  content: InstanceBackupContent;
  keptBackups: number | null;
  encrypted: boolean;
  password: string;
}

const RHYTHM_OPTIONS: {value: BackupRhythm, label: string}[] = [
  {value: 'OFF', label: 'Off'},
  {value: 'DAILY', label: 'Every day'},
  {value: 'WEEKLY', label: 'Every week'},
];

const DAYS: DayOfWeek[] = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];

const isOn = (form: ScheduleForm) => form.rhythm !== 'OFF';

const fieldsFor = (settings?: BackupSettings): FormFieldDefinition<ScheduleForm>[] => [
  {name: 'rhythm', label: 'Back up automatically', type: 'select', options: RHYTHM_OPTIONS},
  {name: 'dayOfWeek', label: 'Day', type: 'select', visible: (form) => form.rhythm === 'WEEKLY',
    options: DAYS.map((day) => ({value: day, label: wordsOf(day)}))},
  {name: 'timeOfDay', label: 'Time', type: 'time', required: true, visible: isOn, helperText: 'In your time zone'},
  {name: 'content', label: 'What to back up', type: 'select', visible: isOn, options: INSTANCE_CONTENT_OPTIONS},
  {name: 'keptBackups', label: 'Automatic backups to keep', type: 'number', required: true, visible: isOn,
    helperText: 'The oldest ones are deleted. Manual and uploaded backups don\'t count.'},
  {name: 'encrypted', label: 'Encrypt with a password', type: 'switch', visible: isOn},
  {name: 'password', label: 'Password', type: 'password', visible: (form) => isOn(form) && form.encrypted,
    required: !settings?.encrypted,
    helperText: settings?.encrypted ? 'Leave empty to keep the current password' :
      PASSWORD_HINT + ' It is stored in the database, so a backup without a password contains it.'},
];

const summaryOf = (settings: BackupSettings): string => {
  if (settings.rhythm === 'OFF') {
    return 'Off';
  }
  const when = settings.rhythm === 'DAILY' ? 'Every day' : 'Every ' + wordsOf(settings.dayOfWeek);
  return when + ' at ' + settings.timeOfDay.slice(0, 5) + ' (' + settings.timeZone + ')';
};

const detailsOf = (settings: BackupSettings): string => [
  contentLabel(settings.content),
  settings.encrypted ? 'encrypted' : 'not encrypted',
  'keeps the newest ' + settings.keptBackups,
].join(', ');

const loadSettings = () => BackupsApi.settings();

export const AutomaticBackups = () => {
  const settings = useAsyncData<BackupSettings | undefined>(loadSettings, undefined);
  const runner = useActionRunner(settings.reload);
  const [editing, setEditing] = useState(false);
  const current = settings.data;

  return (
    <Panel
      title="Automatic backups"
      actions={
        <Button size="small" startIcon={<EditIcon />} onClick={() => setEditing(true)} disabled={!current}>
          Change
        </Button>
      }
    >
      {settings.error && <Alert severity="error">{settings.error}</Alert>}
      {current && <Typography>{summaryOf(current)}</Typography>}
      {current && current.rhythm !== 'OFF' &&
        <Typography variant="body2" color="text.secondary">{detailsOf(current)}</Typography>}
      {current && (
        <EntityFormDialog<ScheduleForm>
          open={editing}
          title="Automatic backups"
          fields={fieldsFor(current)}
          initialValues={{
            rhythm: current.rhythm,
            dayOfWeek: current.dayOfWeek,
            timeOfDay: current.timeOfDay.slice(0, 5),
            content: current.content,
            keptBackups: current.keptBackups,
            encrypted: current.encrypted,
            password: '',
          }}
          onClose={() => setEditing(false)}
          onSubmit={async (values) => {
            const saved = await runner.run('Saved the automatic backups', () => BackupsApi.updateSettings({
              ...values,
              keptBackups: values.keptBackups!,
              password: values.password || null,
              timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
            }));
            if (saved) {
              setEditing(false);
            }
          }}
        />
      )}
    </Panel>
  );
};
