import RefreshIcon from '@mui/icons-material/Refresh';
import {Alert, Button, LinearProgress, Stack, Typography} from '@mui/material';
import {ReactNode} from 'react';
import {Downloads as Overviews, DownloadsApi, UpdateProgress, UpdateStatus} from '../../api';
import {useActionRunner} from '../../hooks/useActionRunner';
import {useAsyncData} from '../../hooks/useAsyncData';
import {useReloadWhile} from '../../hooks/useReloadWhile';
import {formatBytes} from '../bytes';
import {formatFieldValue} from '../collection/fieldValues';
import {Overview} from '../Overview';
import {Panel} from './Panel';
import {Row} from './Row';

const loadDownloads = () => DownloadsApi.overview();

const languageNames = new Intl.DisplayNames(['en'], {type: 'language'});

const progressLabel = ({step, file, done, total}: UpdateProgress) => {
  if (step === 'CHECKING') {
    return 'Checking...';
  }
  if (step === 'DOWNLOADING') {
    return 'Downloading ' + file + ': ' + formatBytes(done) + (total === null ? '' : ' of ' + formatBytes(total));
  }
  return done === total ?
    'Stored everything, now preparing the search. This can take a few minutes.' :
    'Storing ' + done.toLocaleString() + ' of ' + total?.toLocaleString();
};

const Progress = (props: {progress: UpdateProgress}) => {
  const {done, total} = props.progress;
  const measurable = total !== null && done < total;
  return (
    <Alert severity="info" sx={{'& .MuiAlert-message': {flexGrow: 1}}}>
      {progressLabel(props.progress)}
      <LinearProgress
        variant={measurable ? 'determinate' : 'indeterminate'}
        value={measurable ? done / total * 100 : undefined}
        sx={{mt: 1}}
      />
    </Alert>
  );
};

const DownloadPanel = (props: {
  title: string,
  enabled: boolean,
  update: UpdateStatus,
  startLabel: string,
  onStart: () => void,
  children: ReactNode,
}) => {
  const {running, lastCheck} = props.update;
  return (
    <Panel
      title={props.title}
      actions={props.enabled && (
        <Button size="small" startIcon={<RefreshIcon />} onClick={props.onStart} disabled={running !== null}>
          {props.startLabel}
        </Button>
      )}
    >
      <Stack spacing={0.75} sx={{mt: 0.5}}>
        {props.children}
        {props.enabled && lastCheck && (
          <Row label="Last checked">
            {formatFieldValue('datetime', lastCheck.at)}{lastCheck.failure === null && ', up to date'}
          </Row>
        )}
        {props.enabled && lastCheck?.failure && !running && (
          <Alert severity="warning">
            The last update failed: {lastCheck.failure}. The server tries again by itself.
          </Alert>
        )}
        {running && <Progress progress={running} />}
      </Stack>
    </Panel>
  );
};

const Content = (props: {downloads: Overviews, start: (what: string, action: () => Promise<void>) => void}) => {
  const {openFoodFacts, voiceModels} = props.downloads;
  return (
    <Stack spacing={1.5}>
      <DownloadPanel
        title="Open Food Facts"
        enabled={openFoodFacts.enabled}
        update={openFoodFacts.update}
        startLabel="Check for updates"
        onStart={() => props.start('Started the check', DownloadsApi.updateOpenFoodFacts)}
      >
        {openFoodFacts.exported ? (
          <>
            <Row label="Data of">{openFoodFacts.exported}</Row>
            <Row label="Products">{openFoodFacts.products?.toLocaleString()}</Row>
          </>
        ) : (
          <Row label="Status">
            {openFoodFacts.enabled ?
              'On, but no data yet' :
              'Off. Set OPEN_FOOD_FACTS_ENABLED to offer its products in the food diary.'}
          </Row>
        )}
      </DownloadPanel>

      <DownloadPanel
        title="Voice models"
        enabled={voiceModels.enabled}
        update={voiceModels.update}
        startLabel="Download missing"
        onStart={() => props.start('Started the download', DownloadsApi.downloadVoiceModels)}
      >
        <Typography variant="body2" color="text.secondary">
          The Android app gets them from this server to understand spoken commands while cooking.
        </Typography>
        {voiceModels.models.map((model) => (
          <Row key={model.language} label={languageNames.of(model.language) ?? model.language}>
            {model.name}, {model.bytes === null ? 'not downloaded' : formatBytes(model.bytes)}
          </Row>
        ))}
        {!voiceModels.enabled && <Row label="Status">The download is turned off.</Row>}
      </DownloadPanel>
    </Stack>
  );
};

// What the server gets from elsewhere by itself, followed while it does.
export const Downloads = () => {
  const downloads = useAsyncData<Overviews | undefined>(loadDownloads, undefined);
  const {data, reload} = downloads;
  const runner = useActionRunner(reload);
  useReloadWhile(Boolean(data?.openFoodFacts.update.running ?? data?.voiceModels.update.running), data, reload);

  return (
    <Overview data={{...downloads, loading: downloads.loading && !data}}>
      {(loaded) => <Content downloads={loaded} start={runner.run} />}
    </Overview>
  );
};
