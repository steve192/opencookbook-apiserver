import RefreshIcon from '@mui/icons-material/Refresh';
import {Button, LinearProgress, Typography} from '@mui/material';
import {useState} from 'react';
import {InstanceApi, StorageFolder, StorageReport, StorageUsage as Usage} from '../../api';
import {useActionRunner} from '../../hooks/useActionRunner';
import {useAsyncData} from '../../hooks/useAsyncData';
import {formatBytes} from '../bytes';
import {formatFieldValue} from '../collection/fieldValues';
import {CountList} from '../CountList';
import {Overview} from '../Overview';
import {Stat, StatTiles} from '../StatTiles';
import {Panel} from './Panel';

const NOT_MEASURED = 'Could not be measured';

const loadStorage = () => InstanceApi.storage();

const folderStat = (label: string, folder: StorageFolder | null): Stat => ({
  label,
  value: folder ? formatBytes(folder.bytes) : undefined,
  hint: folder ? folder.files.toLocaleString() + (folder.files === 1 ? ' file' : ' files') : NOT_MEASURED,
});

const statsOf = (usage: Usage): Stat[] => [
  folderStat('Recipe images', usage.images),
  folderStat('Thumbnails', usage.thumbnails),
  {
    label: 'Database',
    value: usage.databaseBytes === null ? undefined : formatBytes(usage.databaseBytes),
    hint: usage.databaseBytes === null ? NOT_MEASURED : undefined,
  },
  {
    label: 'Free disk space',
    value: usage.disk ? formatBytes(usage.disk.usableBytes) : undefined,
    hint: usage.disk ? 'of ' + formatBytes(usage.disk.totalBytes) + ' on the image disk' : NOT_MEASURED,
  },
];

const Measurement = (props: {usage: Usage}) => (
  <>
    <StatTiles stats={statsOf(props.usage)} />
    {props.usage.largestTables ? (
      <CountList
        title="Biggest database tables"
        hint="Including their indexes"
        counts={props.usage.largestTables.map((table) => ({key: table.name, count: table.bytes}))}
        format={formatBytes}
      />
    ) : (
      <Typography variant="body2" color="text.secondary">The biggest tables could not be measured.</Typography>
    )}
  </>
);

// Measured on start and on request only: walking every image is too slow for each visit.
export const StorageUsage = () => {
  const storage = useAsyncData<StorageReport | undefined>(loadStorage, undefined);
  const runner = useActionRunner(storage.reload);
  const [measuring, setMeasuring] = useState(false);

  const measure = async () => {
    setMeasuring(true);
    await runner.run('Measured the storage', InstanceApi.measureStorage);
    setMeasuring(false);
  };

  return (
    <Panel
      title="Storage"
      actions={
        <Button size="small" startIcon={<RefreshIcon />} onClick={measure} disabled={measuring}>
          Measure again
        </Button>
      }
    >
      {measuring && <LinearProgress sx={{mb: 1}} />}
      <Overview data={storage}>
        {({lastMeasurement}) => (
          <>
            <Typography variant="body2" color="text.secondary" sx={{mb: 1.5}}>
              {lastMeasurement ?
                'Measured ' + formatFieldValue('datetime', lastMeasurement.measuredAt) :
                'Not measured yet'}
            </Typography>
            {lastMeasurement && <Measurement usage={lastMeasurement} />}
          </>
        )}
      </Overview>
    </Panel>
  );
};
