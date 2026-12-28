import PersonRemoveIcon from '@mui/icons-material/PersonRemove';
import {Box, ToggleButton, ToggleButtonGroup, Typography} from '@mui/material';
import {useMemo, useState} from 'react';
import {Feature, FeatureAudience, FeatureRelease, FeaturesApi, FeatureTester} from '../api';
import {CollectionScreen} from '../components/collection/CollectionScreen';
import {FieldDefinition, RowAction} from '../components/collection/types';
import {AddTestersDialog} from '../components/features/AddTestersDialog';
import {Panel} from '../components/instance/Panel';
import {Overview} from '../components/Overview';
import {ActionRunner, useActionRunner} from '../hooks/useActionRunner';
import {AsyncData, useAsyncData} from '../hooks/useAsyncData';

const FEATURES: Record<Feature, {name: string, description: string}> = {
  FOOD_DIARY: {name: 'Food diary', description: 'Calorie tracking with its own tab, barcodes and statistics.'},
};

const AUDIENCES: Record<FeatureAudience, string> = {
  NOBODY: 'Nobody',
  SELECTED: 'Selected people',
  EVERYBODY: 'Everybody',
};

const fields: FieldDefinition<FeatureTester>[] = [
  {key: 'emailAddress', label: 'Email address', width: 260},
  {key: 'lastActiveAt', label: 'Last active', kind: 'datetime', width: 180, filter: 'recency'},
  {key: 'since', label: 'Added', kind: 'datetime', width: 180, filter: 'recency'},
];

const usersOf = (count: number) => count === 1 ? '1 person has' : count + ' people have';

const AudienceChoice = ({release, runner}: {release: FeatureRelease, runner: ActionRunner}) => {
  const {name, description} = FEATURES[release.feature];
  return (
    <Panel title={name} actions={
      <ToggleButtonGroup exclusive size="small" color="primary" value={release.audience}
        aria-label={'Who has the ' + name.toLowerCase()}
        onChange={(_event, audience: FeatureAudience | null) => audience && runner.run(
            name + ': ' + AUDIENCES[audience].toLowerCase(),
            () => FeaturesApi.setAudience(release.feature, audience))}>
        {Object.entries(AUDIENCES).map(([audience, label]) => (
          <ToggleButton key={audience} value={audience}>{label}</ToggleButton>
        ))}
      </ToggleButtonGroup>
    }>
      <Typography variant="body2" color="text.secondary">
        {description} {usersOf(release.turnedOn)} turned it on.
      </Typography>
    </Panel>
  );
};

const FeaturePage = (props: {release: FeatureRelease, releases: AsyncData<FeatureRelease[] | undefined>}) => {
  const {release, releases} = props;
  const runner = useActionRunner(releases.reload);
  const [adding, setAdding] = useState(false);
  const testers = useMemo(() => ({...releases, data: release.testers}), [releases, release.testers]);

  const rowActions = useMemo<RowAction<FeatureTester>[]>(() => [{
    label: 'Remove',
    icon: <PersonRemoveIcon fontSize="small" />,
    color: 'error',
    confirm: (tester) => 'Hide it from ' + tester.emailAddress + '? What they stored stays.',
    onRun: (tester) => runner.run('Removed ' + tester.emailAddress,
        () => FeaturesApi.removeTester(release.feature, tester.userId)),
  }], [runner, release.feature]);

  const header = <Box sx={{mb: 2}}><AudienceChoice release={release} runner={runner} /></Box>;
  return release.audience !== 'SELECTED' ? header : (
    <>
      <CollectionScreen
        title="People who have it"
        header={header}
        fields={fields}
        data={testers}
        getRowId={(tester) => tester.userId}
        detailsTitle={(tester) => tester.emailAddress}
        rowActions={rowActions}
        onCreate={() => setAdding(true)}
        createLabel="Add people"
        emptyMessage="Nobody has it yet"
      />
      {adding && <AddTestersDialog testers={release.testers} onClose={() => setAdding(false)}
        onAdd={(users) => runner.runAll('Added people', users,
            (user) => FeaturesApi.addTester(release.feature, user.userId))} />}
    </>
  );
};

/** Who can already use a feature that is still being tried out. */
export const FeaturesScreen = () => {
  const releases = useAsyncData<FeatureRelease[] | undefined>(FeaturesApi.getAll, undefined);
  return (
    <Overview data={releases}>
      {(all) => all.map((release) => <FeaturePage key={release.feature} release={release} releases={releases} />)}
    </Overview>
  );
};
