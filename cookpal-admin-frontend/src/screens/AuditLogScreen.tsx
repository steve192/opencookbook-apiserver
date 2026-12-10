import {AuditCredential, AuditLogApi, AuditStatistics} from '../api';
import {AuditEntries, CREDENTIAL_LABELS} from '../components/AuditEntries';
import {formatFieldValue} from '../components/collection/fieldValues';
import {wordsOf} from '../components/enumLabels';
import {Overview} from '../components/Overview';
import {shareOf} from '../components/percent';
import {PanelGrid} from '../components/PanelGrid';
import {CountList} from '../components/CountList';
import {StatTiles} from '../components/StatTiles';
import {TabbedScreen} from '../components/TabbedScreen';
import {useAsyncData} from '../hooks/useAsyncData';

const dayOf = (key: string) => formatFieldValue('date', key);

const AuditOverview = () => {
  const statistics = useAsyncData<AuditStatistics | undefined>(AuditLogApi.statistics, undefined);
  return (
    <Overview data={statistics}>
      {(stats) => (
        <>
          <StatTiles title="People" stats={[
            {label: 'Today', value: stats.peopleToday},
            {label: 'Last 7 days', value: stats.peopleLast7Days},
            {label: 'Last 30 days', value: stats.peopleLast30Days},
          ]} />
          <StatTiles title="Changes in the last 30 days" stats={[
            {label: 'Changes', value: stats.changes},
            {label: 'Refused', value: stats.refused, hint: shareOf(stats.refused, stats.changes, 'all')},
            {
              label: 'Failed',
              value: stats.failed,
              color: stats.failed > 0 ? 'error' : undefined,
              hint: shareOf(stats.failed, stats.changes, 'all'),
            },
          ]} />
          <PanelGrid>
            <CountList title="Changes per day" hint="Last 30 days, days without changes left out"
              counts={stats.changesPerDay} labelOf={dayOf} />
            <CountList title="Most frequent actions" hint="Last 30 days" counts={stats.actions} labelOf={wordsOf} />
            <CountList title="Changes by caller" hint="Last 30 days" counts={stats.byCredential}
              labelOf={(key) => CREDENTIAL_LABELS[key as AuditCredential]} />
            <CountList title="Reasons for refusals and failures" hint="Last 30 days" counts={stats.reasons}
              labelOf={wordsOf} />
            <CountList title="Actions failing most" hint="Last 30 days" counts={stats.failingActions}
              labelOf={wordsOf} />
          </PanelGrid>
        </>
      )}
    </Overview>
  );
};

export const AuditLogScreen = () => (
  <TabbedScreen tabs={[
    {key: 'overview', label: 'Overview', element: <AuditOverview />},
    {key: 'entries', label: 'Entries', element: <AuditEntries title="Entries" />},
  ]} />
);
