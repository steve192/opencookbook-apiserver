import {Weekplan, WeekplanStatistics, WeekplansApi} from '../api';
import {CollectionScreen} from '../components/collection/CollectionScreen';
import {FieldDefinition} from '../components/collection/types';
import {Overview} from '../components/Overview';
import {shareOf} from '../components/percent';
import {PanelGrid} from '../components/PanelGrid';
import {CountList} from '../components/CountList';
import {scopeFields, scopeLabel} from '../components/scopeFields';
import {StatTiles} from '../components/StatTiles';
import {TabbedScreen} from '../components/TabbedScreen';
import {useAsyncData, useCollection} from '../hooks/useAsyncData';

const mealsOf = (plan: Weekplan) => plan.recipeMeals + plan.quickMeals + plan.leftoverMeals;

const fields: FieldDefinition<Weekplan>[] = [
  ...scopeFields<Weekplan>((plan) => plan.scope),
  {key: 'plannedDays', label: 'Planned days', kind: 'number', width: 120},
  {key: 'meals', label: 'Meals', kind: 'number', width: 90, value: mealsOf},
  {key: 'recipeMeals', label: 'Recipes', kind: 'number', width: 90, importance: 'secondary'},
  {key: 'quickMeals', label: 'Quick meals', kind: 'number', width: 110, importance: 'secondary'},
  {key: 'leftoverMeals', label: 'Leftovers', kind: 'number', width: 100, importance: 'secondary'},
  {key: 'firstDate', label: 'First day', kind: 'date', width: 120, importance: 'secondary'},
  {key: 'lastDate', label: 'Last day', kind: 'date', width: 120},
  {key: 'lastChange', label: 'Last edited', kind: 'datetime', width: 180, filter: 'recency'},
  {key: 'draftsGenerated', label: 'Drafts (30 days)', kind: 'number', width: 140, importance: 'secondary'},
  {key: 'draftsAccepted', label: 'Accepted drafts (30 days)', kind: 'number', width: 190, importance: 'secondary'},
];

const WeekplanOverview = () => {
  const statistics = useAsyncData<WeekplanStatistics | undefined>(WeekplansApi.statistics, undefined);
  return (
    <Overview data={statistics}>
      {(stats) => {
        const meals = stats.recipeMeals + stats.quickMeals + stats.leftoverMeals;
        return (
          <>
            <StatTiles title="Now" stats={[
              {label: 'Personal plans', value: stats.personalPlans},
              {label: 'Household plans', value: stats.householdPlans},
              {label: 'Planned days', value: stats.plannedDays},
              {
                label: 'Meals per day',
                value: stats.plannedDays > 0 ? (meals / stats.plannedDays).toFixed(1) : undefined,
                hint: 'On planned days',
              },
              {
                label: 'Days planned ahead',
                value: stats.medianDaysPlannedAhead ?? undefined,
                hint: 'Median, plans with a meal from today on',
              },
            ]} />
            <StatTiles title="Last 30 days" stats={[
              {label: 'People planning', value: stats.peoplePlanning},
              {label: 'Day changes', value: stats.daySaves},
              {label: 'Drafts generated', value: stats.draftsGenerated},
              {label: 'Drafts accepted', value: stats.draftsAccepted,
                hint: shareOf(stats.draftsAccepted, stats.draftsGenerated, 'generated')},
              {label: 'Drafts discarded', value: stats.draftsDiscarded},
              {label: 'Rerolls', value: stats.draftsRerolled + stats.slotsRerolled,
                hint: stats.slotsRerolled + ' for single meals'},
              {label: 'Items listed for meals', value: stats.itemsListedForMeals},
            ]} />
            <PanelGrid>
              <CountList title="Planned meals, by kind" hint="All planned days" counts={[
                {key: 'Recipe', count: stats.recipeMeals},
                {key: 'Quick meal', count: stats.quickMeals},
                {key: 'Leftovers', count: stats.leftoverMeals},
              ]} />
            </PanelGrid>
          </>
        );
      }}
    </Overview>
  );
};

const Plans = () => {
  const plans = useCollection(WeekplansApi.getAll);
  return (
    <CollectionScreen
      title="Plans"
      fields={fields}
      data={plans}
      getRowId={(plan) => plan.scope.householdId ?? 'user-' + plan.scope.userId}
      detailsTitle={(plan) => scopeLabel(plan.scope)}
      defaultSort={{key: 'lastChange', descending: true}}
      emptyMessage="Nobody has planned a meal yet"
    />
  );
};

export const WeekplansScreen = () => (
  <TabbedScreen tabs={[
    {key: 'overview', label: 'Overview', element: <WeekplanOverview />},
    {key: 'plans', label: 'Plans', element: <Plans />},
  ]} />
);
