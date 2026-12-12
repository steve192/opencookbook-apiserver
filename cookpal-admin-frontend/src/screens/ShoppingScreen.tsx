import {Chip} from '@mui/material';
import {AdminShoppingList, ShoppingApi, ShoppingRegular, ShoppingStatistics} from '../api';
import {CollectionScreen} from '../components/collection/CollectionScreen';
import {FieldDefinition} from '../components/collection/types';
import {Overview} from '../components/Overview';
import {percentOf} from '../components/percent';
import {PanelGrid} from '../components/PanelGrid';
import {CountList} from '../components/CountList';
import {scopeFields} from '../components/scopeFields';
import {StatTiles} from '../components/StatTiles';
import {TabbedScreen} from '../components/TabbedScreen';
import {AsyncData, useAsyncData, useCollection} from '../hooks/useAsyncData';

const HOUR_SECONDS = 60 * 60;

const durationOf = (seconds: number | null) => {
  if (seconds === null) {
    return undefined;
  }
  return seconds < 2 * 24 * HOUR_SECONDS ?
    (seconds / HOUR_SECONDS).toFixed(1) + ' h' :
    (seconds / 24 / HOUR_SECONDS).toFixed(1) + ' days';
};

const listName = (name: string | null) => name ?? 'Default list';

const REGULAR_STATES: Record<ShoppingRegular['state'], {label: string, color: 'success' | 'default' | 'warning'}> = {
  SUGGESTING: {label: 'Suggesting', color: 'success'},
  MUTED: {label: 'Muted', color: 'warning'},
  NO_RHYTHM: {label: 'No rhythm yet', color: 'default'},
};

const listFields: FieldDefinition<AdminShoppingList>[] = [
  {key: 'name', label: 'Name', width: 180, value: (list) => listName(list.name)},
  ...scopeFields<AdminShoppingList>((list) => list.scope),
  {key: 'itemsOnList', label: 'On the list', kind: 'number', width: 110},
  {key: 'boughtRecently', label: 'Bought (30 days)', kind: 'number', width: 140},
  {key: 'regularItems', label: 'Regular items with a rhythm', kind: 'number', width: 200, importance: 'secondary'},
  {key: 'peopleChanging', label: 'People changing (30 days)', kind: 'number', width: 190, importance: 'secondary'},
  {key: 'lastChange', label: 'Last edited', kind: 'datetime', width: 180, filter: 'recency'},
  {key: 'createdOn', label: 'Created', kind: 'datetime', width: 180, importance: 'secondary', filter: 'recency'},
  {key: 'id', label: 'Id', kind: 'number', importance: 'reference'},
];

const regularFields: FieldDefinition<ShoppingRegular>[] = [
  {key: 'name', label: 'Item', width: 180},
  {key: 'list', label: 'List', width: 160, value: (regular) => listName(regular.listName), filter: 'options'},
  ...scopeFields<ShoppingRegular>((regular) => regular.scope),
  {key: 'everyDays', label: 'Every (days)', kind: 'number', width: 110},
  {
    key: 'state',
    label: 'State',
    width: 140,
    value: (regular) => REGULAR_STATES[regular.state].label,
    render: (regular) => (
      <Chip size="small" color={REGULAR_STATES[regular.state].color} label={REGULAR_STATES[regular.state].label} />
    ),
    filter: 'options',
  },
  {key: 'lastBoughtAt', label: 'Last bought', kind: 'datetime', width: 180, filter: 'recency'},
  {key: 'suggestAt', label: 'Next suggestion', kind: 'datetime', width: 180, importance: 'secondary'},
  {key: 'id', label: 'Id', kind: 'number', importance: 'reference'},
];

const ShoppingOverview = (props: {statistics: AsyncData<ShoppingStatistics | undefined>}) => (
  <Overview data={props.statistics}>
    {(stats) => (
      <>
        <StatTiles title="Now" stats={[
          {label: 'Lists', value: stats.lists},
          {label: 'Household lists', value: stats.householdLists},
          {label: 'People with a list', value: stats.peopleWithAList, hint: 'Owners and household members'},
          {label: 'Items on lists', value: stats.itemsOnLists},
          {label: 'Regular items', value: stats.regularsWithARhythm, hint: 'With a rhythm'},
          {label: 'Usually at home', value: stats.staples},
          {
            label: 'Listed until bought',
            value: durationOf(stats.medianSecondsListedToBought),
            hint: 'Median, items bought in the last 30 days',
          },
        ]} />
        <StatTiles title="Last 30 days" stats={[
          {label: 'Lists changed', value: stats.listsChanged},
          {label: 'People changing lists', value: stats.peopleChangingLists},
          {label: 'Items bought', value: stats.itemsBought},
          {label: 'Items removed', value: stats.itemsRemoved},
          {label: 'Bring exports', value: stats.bringExports},
          {
            label: 'Household lists in joint use',
            value: stats.householdListsInJointUse,
            hint: 'Changed by more than one person',
          },
        ]} />
        <PanelGrid>
          <CountList title="Items added, by where they came from" hint="Last 30 days" counts={[
            {key: 'Typed', count: stats.addedTyped},
            {key: 'For a planned meal', count: stats.addedForMeal},
            {key: 'For a recipe', count: stats.addedForRecipe},
            {key: 'From a suggestion', count: stats.addedFromSuggestion},
          ]} />
        </PanelGrid>
      </>
    )}
  </Overview>
);

const ShoppingLists = () => {
  const lists = useCollection(ShoppingApi.lists);
  return (
    <CollectionScreen
      title="Lists"
      fields={listFields}
      data={lists}
      getRowId={(list) => list.id}
      detailsTitle={(list) => listName(list.name)}
      emptyMessage="Nobody has opened a shopping list yet"
    />
  );
};

const RegularItems = (props: {statistics: AsyncData<ShoppingStatistics | undefined>}) => {
  const regulars = useCollection(ShoppingApi.regulars);
  const stats = props.statistics.data;
  const taken = stats?.addedFromSuggestion ?? 0;
  const answered = taken + (stats?.suggestionsPostponed ?? 0) + (stats?.suggestionsMuted ?? 0);
  return (
    <CollectionScreen
      title="Regular items"
      fields={regularFields}
      data={regulars}
      getRowId={(regular) => regular.id}
      detailsTitle={(regular) => regular.name}
      emptyMessage="Nothing has been bought yet"
      header={
        <>
          <StatTiles title="Now" stats={[
            {label: 'With a rhythm', value: stats?.regularsWithARhythm},
            {label: 'Lists with one', value: stats?.listsWithARhythm},
            {label: 'Muted', value: stats?.mutedRegulars},
          ]} />
          <StatTiles title="Suggestions in the last 30 days" stats={[
            {label: 'Taken', value: stats && taken},
            {label: 'Not now', value: stats?.suggestionsPostponed},
            {label: 'Muted', value: stats?.suggestionsMuted},
            {label: 'Taken rate', value: stats && percentOf(taken, answered), hint: 'Of all answered suggestions'},
          ]} />
        </>
      }
    />
  );
};

export const ShoppingScreen = () => {
  const statistics = useAsyncData<ShoppingStatistics | undefined>(ShoppingApi.statistics, undefined);
  return (
    <TabbedScreen tabs={[
      {key: 'overview', label: 'Overview', element: <ShoppingOverview statistics={statistics} />},
      {key: 'lists', label: 'Lists', element: <ShoppingLists />},
      {key: 'regulars', label: 'Regular items', element: <RegularItems statistics={statistics} />},
    ]} />
  );
};
