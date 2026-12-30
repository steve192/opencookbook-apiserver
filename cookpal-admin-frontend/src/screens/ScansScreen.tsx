import DeleteIcon from '@mui/icons-material/Delete';
import RestartAltIcon from '@mui/icons-material/RestartAlt';
import {Alert, Box, Button, Chip, LinearProgress, Paper, Stack, Typography} from '@mui/material';
import {useCallback, useMemo} from 'react';
import {MlApi, MlJob, MlJobStatus, MlQuota, MlStatistics, ScanAllowance} from '../api';
import {CollectionScreen} from '../components/collection/CollectionScreen';
import {BulkAction, FieldDefinition, RowAction} from '../components/collection/types';
import {StatTiles} from '../components/StatTiles';
import {useActionRunner} from '../hooks/useActionRunner';
import {AsyncData, useAsyncData, useCollection} from '../hooks/useAsyncData';

const NO_STATISTICS: MlStatistics = {
  available: false,
  totalJobs: 0,
  jobsByStatus: {} as Record<MlJobStatus, number>,
  recentFailures: [],
};

const NO_QUOTA: MlQuota = {dailyLimits: {SCANS: 0, PACKAGES: 0}, users: []};

const ALLOWANCES: {allowance: ScanAllowance, label: string}[] = [
  {allowance: 'SCANS', label: 'Recipes and ingredients'},
  {allowance: 'PACKAGES', label: 'Packages'},
];

const STATUS_COLOURS: Record<MlJobStatus, 'default' | 'info' | 'success' | 'error' | 'warning'> = {
  QUEUED: 'info',
  PROCESSING: 'info',
  COMPLETED: 'success',
  FAILED: 'error',
  CANCELLED: 'warning',
};

/** The scan service's names for what it was asked to read. */
const KINDS: Record<string, string> = {
  recipe_ocr: 'Recipe',
  ingredient_scan: 'Ingredients',
  nutrition_label: 'Nutrition label',
  package_front: 'Brand and name',
};

const fields: FieldDefinition<MlJob>[] = [
  {key: 'ownerEmailAddress', label: 'Scanned by', width: 220, filter: 'options'},
  {
    key: 'status',
    filter: 'options',
    label: 'State',
    width: 130,
    render: (job) => <Chip size="small" color={STATUS_COLOURS[job.status]} label={job.status} />,
  },
  {key: 'createdOn', label: 'Started', kind: 'datetime', width: 180, filter: 'recency'},
  {key: 'errorMessage', label: 'Problem', width: 240, importance: 'secondary'},
  {key: 'jobType', label: 'Kind', width: 140, importance: 'secondary', filter: 'options',
    value: (job) => KINDS[job.jobType] ?? job.jobType},
  {key: 'queuePosition', label: 'In queue', kind: 'number', width: 110, importance: 'secondary'},
  {
    key: 'countsTowardsQuota',
    label: 'Counts',
    kind: 'boolean',
    width: 100,
    importance: 'secondary',
  },
  {key: 'finishedAt', label: 'Finished', kind: 'datetime', width: 180, importance: 'secondary'},
  {key: 'id', label: 'Scan id', importance: 'reference'},
  {key: 'remoteJobId', label: 'Subsystem id', importance: 'reference'},
  {key: 'errorCode', label: 'Error code', importance: 'reference'},
  {key: 'errorRetryable', label: 'Worth retrying', kind: 'boolean', importance: 'reference'},
  {key: 'hasResult', label: 'Has a result', kind: 'boolean', importance: 'reference'},
];

export const ScansScreen = () => {
  const jobs = useCollection(MlApi.getJobs);
  const statistics = useAsyncData(MlApi.statistics, NO_STATISTICS);
  const quota = useAsyncData(MlApi.quota, NO_QUOTA);

  const reload = useCallback(() => {
    jobs.reload();
    statistics.reload();
    quota.reload();
  }, [jobs.reload, statistics.reload, quota.reload]);
  const runner = useActionRunner(reload);

  const stats = useMemo(() => [
    {
      label: 'Subsystem',
      value: statistics.data.available ? 'Reachable' : 'Unreachable',
      color: statistics.data.available ? 'success.main' : 'error.main',
    },
    {label: 'Scans', value: statistics.data.totalJobs},
    {label: 'Running', value: (statistics.data.jobsByStatus.QUEUED ?? 0) +
      (statistics.data.jobsByStatus.PROCESSING ?? 0)},
    {label: 'Failed', value: statistics.data.jobsByStatus.FAILED ?? 0, color: 'error.main'},
  ], [statistics.data]);

  // Memoised: the table rebuilds every column when these change identity.
  const rowActions = useMemo<RowAction<MlJob>[]>(() => [
    {
      label: 'Reset',
      icon: <RestartAltIcon fontSize="small" />,
      confirm: (job) => 'Reset this scan? It is stopped if it is still running, and it stops ' +
        'counting against ' + (job.ownerEmailAddress ?? 'its owner') + '\'s allowance.',
      onRun: (job) => runner.run('Reset the scan', () => MlApi.resetJob(job.id)),
    },
    {
      label: 'Delete',
      icon: <DeleteIcon fontSize="small" />,
      color: 'error',
      confirm: () => 'Delete this scan and its result?',
      onRun: (job) => runner.run('Deleted the scan', () => MlApi.deleteJob(job.id)),
    },
  ], [runner]);

  const bulkActions = useMemo<BulkAction<MlJob>[]>(() => [
    {
      label: 'Reset',
      icon: <RestartAltIcon fontSize="small" />,
      confirm: (selected) => 'Reset ' + selected.length + ' scan(s)?',
      onRun: (selected) => runner.runAll('Reset', selected, (job) => MlApi.resetJob(job.id)),
    },
    {
      label: 'Delete',
      icon: <DeleteIcon fontSize="small" />,
      confirm: (selected) => 'Delete ' + selected.length + ' scan(s) and their results?',
      onRun: (selected) => runner.runAll('Deleted', selected, (job) => MlApi.deleteJob(job.id)),
    },
  ], [runner]);

  if (jobs.errorStatus === 404) {
    return (
      <Alert severity="info">
        This instance has no machine learning subsystem configured, so nothing is being scanned.
      </Alert>
    );
  }

  return (
    <CollectionScreen
      title="Scans"
      fields={fields}
      data={jobs}
      getRowId={(job) => job.id}
      detailsTitle={(job) => 'Scan by ' + (job.ownerEmailAddress ?? 'somebody')}
      emptyMessage="Nobody has scanned anything yet"
      header={
        <>
          <StatTiles stats={stats} />
          <QuotaPanel
            quota={quota}
            onReset={(userId, emailAddress) => runner.run(
                'Gave ' + emailAddress + ' their allowance back',
                () => MlApi.resetQuota(userId),
            )}
          />
        </>
      }
      rowActions={rowActions}
      bulkActions={bulkActions}
    />
  );
};

const QuotaPanel = (props: {
  quota: AsyncData<MlQuota>,
  onReset: (userId: number, emailAddress: string) => void,
}) => {
  const {dailyLimits, users} = props.quota.data;

  return (
    <Paper variant="outlined" sx={{p: 2, mb: 2}}>
      <Stack direction="row" spacing={1} sx={{alignItems: 'center', mb: 1}}>
        <Typography variant="subtitle1">Today&apos;s allowances per person</Typography>
        {ALLOWANCES.map(({allowance, label}) => (
          <Chip key={allowance} size="small" label={label + ': ' + (dailyLimits[allowance] || 'no limit')} />
        ))}
      </Stack>
      {props.quota.loading && <LinearProgress />}
      {users.length === 0 ? (
        <Typography variant="body2" color="text.secondary">Nobody has scanned anything today</Typography>
      ) : (
        <Stack spacing={1}>
          {users.map((usage) => (
            <Stack
              key={usage.userId}
              direction={{xs: 'column', sm: 'row'}}
              spacing={3}
              sx={{alignItems: {xs: 'stretch', sm: 'center'}}}
            >
              <Typography variant="body2" sx={{flexGrow: 1, wordBreak: 'break-word'}}>
                {usage.emailAddress}
              </Typography>
              {ALLOWANCES.map(({allowance, label}) => (
                <AllowanceUse
                  key={allowance}
                  label={label}
                  used={usage.used[allowance] ?? 0}
                  dailyLimit={dailyLimits[allowance]}
                />
              ))}
              <Button
                size="small"
                startIcon={<RestartAltIcon />}
                onClick={() => props.onReset(usage.userId, usage.emailAddress)}
              >
                Give back
              </Button>
            </Stack>
          ))}
        </Stack>
      )}
    </Paper>
  );
};

const AllowanceUse = (props: {label: string, used: number, dailyLimit: number}) => {
  const {label, used, dailyLimit} = props;
  const exhausted = dailyLimit > 0 && used >= dailyLimit;

  return (
    <Box sx={{minWidth: 200}}>
      <Typography variant="body2" color={exhausted ? 'error.main' : undefined}>
        {label}: {used}{dailyLimit > 0 ? ' of ' + dailyLimit : ''} used
      </Typography>
      {dailyLimit > 0 && (
        <LinearProgress
          variant="determinate"
          color={exhausted ? 'error' : 'primary'}
          value={Math.min(100, (used / dailyLimit) * 100)}
        />
      )}
    </Box>
  );
};
