import {Alert} from '@mui/material';
import {ImportsApi, ImportStatistics, MlJobStatus} from '../api';
import {AuditEntries} from '../components/AuditEntries';
import {wordsOf} from '../components/enumLabels';
import {Overview} from '../components/Overview';
import {percentOf, shareOf} from '../components/percent';
import {PanelGrid} from '../components/PanelGrid';
import {CountList} from '../components/CountList';
import {StatTiles} from '../components/StatTiles';
import {TabbedScreen} from '../components/TabbedScreen';
import {useAsyncData} from '../hooks/useAsyncData';

const ImportOverview = () => {
  const statistics = useAsyncData<ImportStatistics | undefined>(ImportsApi.statistics, undefined);
  return (
    <Overview data={statistics}>
      {(stats) => {
        const outcomes = stats.attemptsByOutcome;
        const attempts = outcomes.SUCCEEDED + outcomes.REFUSED + outcomes.FAILED;
        return (
          <>
            <StatTiles title="Attempts in the last 30 days" stats={[
              {label: 'Attempts', value: attempts},
              {label: 'Saved', value: stats.saved},
              {label: 'Shown as a draft', value: stats.drafts},
              {label: 'Refused', value: outcomes.REFUSED},
              {label: 'Failed', value: outcomes.FAILED, color: outcomes.FAILED > 0 ? 'error' : undefined},
              {label: 'Success rate', value: percentOf(outcomes.SUCCEEDED, attempts)},
              {label: 'People importing', value: stats.peopleImporting},
            ]} />
            <PanelGrid>
              <CountList title="Link or text" hint="Last 30 days" counts={stats.inputs} labelOf={wordsOf} />
              <CountList title="Reasons for refusals and failures" hint="Last 30 days" counts={stats.reasons}
                labelOf={wordsOf} />
              <CountList title="Sites tried" hint="Last 30 days" counts={stats.hosts} />
              <CountList title="Sites that did not work" hint="Last 30 days, what to support next"
                counts={stats.unsuccessfulHosts} />
              <CountList title="Importers" hint="Last 30 days, which reader handled a link"
                counts={stats.importers} />
            </PanelGrid>
            <StatTiles title="All recipes" stats={[
              {label: 'Recipes', value: stats.recipes},
              {label: 'With a source link', value: stats.recipesWithSourceLink,
                hint: shareOf(stats.recipesWithSourceLink, stats.recipes, 'all')},
            ]} />
            <PanelGrid>
              <CountList title="Sites of recipes with a source link" hint="All recipes, also from before the log"
                counts={stats.sourceHosts} />
            </PanelGrid>
            {stats.scansByStatus ? (
              <StatTiles title="Recipe scans started in the last 30 days" stats={
                (Object.entries(stats.scansByStatus) as [MlJobStatus, number][])
                    .map(([status, count]) => ({label: wordsOf(status), value: count}))
              } />
            ) : (
              <Alert severity="info">Recipe scanning is not set up on this instance.</Alert>
            )}
          </>
        );
      }}
    </Overview>
  );
};

export const ImportsScreen = () => (
  <TabbedScreen tabs={[
    {key: 'overview', label: 'Overview', element: <ImportOverview />},
    {key: 'attempts', label: 'Attempts', element: <AuditEntries title="Attempts" action="RECIPE_IMPORTED" />},
  ]} />
);
