import {RecipeCollection, RecipeCollectionsApi, RecipeCollectionStatistics} from '../api';
import {CollectionScreen} from '../components/collection/CollectionScreen';
import {FieldDefinition} from '../components/collection/types';
import {CountList} from '../components/CountList';
import {wordsOf} from '../components/enumLabels';
import {Overview} from '../components/Overview';
import {PanelGrid} from '../components/PanelGrid';
import {shareOf} from '../components/percent';
import {StatTiles} from '../components/StatTiles';
import {TabbedScreen} from '../components/TabbedScreen';
import {useAsyncData, useCollection} from '../hooks/useAsyncData';

const fields: FieldDefinition<RecipeCollection>[] = [
  {key: 'title', label: 'Title', width: 220},
  {key: 'ownerEmailAddress', label: 'Owner', width: 220, filter: 'options'},
  {
    key: 'automatic',
    label: 'Filled',
    width: 130,
    value: (collection) => collection.automatic ? 'Automatically' : 'By hand',
    filter: 'options',
  },
  {key: 'recipes', label: 'Recipes', kind: 'number', width: 100},
  {
    key: 'filters',
    label: 'Filters',
    width: 220,
    value: (collection) => collection.filters.map(wordsOf).join(', '),
    importance: 'secondary',
  },
  {key: 'onStartPage', label: 'On the start page', kind: 'boolean', width: 150, importance: 'secondary',
    filter: 'options'},
  {key: 'hiddenInAHousehold', label: 'Hidden in a household', kind: 'boolean', width: 180, importance: 'secondary',
    filter: 'options'},
  {key: 'createdOn', label: 'Created', kind: 'datetime', width: 180, importance: 'secondary', filter: 'recency'},
  {key: 'lastChange', label: 'Last changed', kind: 'datetime', width: 180, filter: 'recency'},
  {key: 'id', label: 'Collection id', kind: 'number', importance: 'reference'},
];

const CollectionOverview = () => {
  const statistics = useAsyncData<RecipeCollectionStatistics | undefined>(RecipeCollectionsApi.statistics, undefined);
  return (
    <Overview data={statistics}>
      {(stats) => {
        const all = stats.filledByHand + stats.automatic;
        return (
          <>
            <StatTiles title="Now" stats={[
              {label: 'Collections', value: all},
              {label: 'Automatic', value: stats.automatic, hint: shareOf(stats.automatic, all, 'all')},
              {label: 'Owners', value: stats.people, hint: 'People with a collection'},
              {label: 'Recipes', value: stats.recipesInCollections, hint: 'Put in a collection by hand'},
              {label: 'Empty', value: stats.empty, hint: 'Filled by hand, without a recipe'},
              {label: 'On the start page', value: stats.onStartPage, hint: shareOf(stats.onStartPage, all, 'all')},
              {label: 'Hidden', value: stats.hiddenInAHousehold, hint: 'In at least one household'},
            ]} />
            <StatTiles title="Last 30 days" stats={[
              {label: 'People changing collections', value: stats.peopleChanging},
              {label: 'Created', value: stats.created},
              {label: 'Recipe changes', value: stats.recipeChanges, hint: 'Times recipes were put in or taken out'},
              {label: 'Settings changes', value: stats.settingsChanges},
              {label: 'Deleted', value: stats.deleted},
            ]} />
            <PanelGrid>
              <CountList title="Filters of automatic collections" hint="Collections using each"
                counts={stats.filters} labelOf={wordsOf} />
            </PanelGrid>
          </>
        );
      }}
    </Overview>
  );
};

const Collections = () => {
  const collections = useCollection(RecipeCollectionsApi.getAll);
  return (
    <CollectionScreen
      title="Collections"
      fields={fields}
      data={collections}
      getRowId={(collection) => collection.id}
      detailsTitle={(collection) => collection.title}
      defaultSort={{key: 'lastChange', descending: true}}
      emptyMessage="Nobody has made a collection yet"
    />
  );
};

export const RecipeCollectionsScreen = () => (
  <TabbedScreen tabs={[
    {key: 'overview', label: 'Overview', element: <CollectionOverview />},
    {key: 'collections', label: 'Collections', element: <Collections />},
  ]} />
);
