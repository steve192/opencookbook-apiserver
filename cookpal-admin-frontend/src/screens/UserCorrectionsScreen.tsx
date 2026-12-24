import BlockIcon from '@mui/icons-material/Block';
import TranslateIcon from '@mui/icons-material/Translate';
import {Alert} from '@mui/material';
import {useMemo, useState} from 'react';
import {CatalogueApi, NameRulesApi, NutritionReportsApi, UserCorrection} from '../api';
import {CollectionScreen} from '../components/collection/CollectionScreen';
import {FieldDefinition, RowAction} from '../components/collection/types';
import {describeFood, formatConfidence} from '../components/foodLabels';
import {EntityFormDialog} from '../components/form/EntityFormDialog';
import {nameLanguageField} from '../components/form/nameLanguageField';
import {useActionRunner} from '../hooks/useActionRunner';
import {useCollection} from '../hooks/useAsyncData';
import {useCatalogueLanguages} from '../hooks/useCatalogueLanguages';

const fields: FieldDefinition<UserCorrection>[] = [
  {key: 'name', label: 'Name', width: 200},
  {key: 'userCount', label: 'Users', kind: 'number', width: 90},
  {key: 'food', label: 'Users linked it to', width: 260,
    value: (correction) => correction.food ? describeFood(correction.food, correction.language) : 'No food'},
  {key: 'matcherFood', label: 'Matcher suggests', width: 260,
    value: (correction) => correction.matcherFood ?
      describeFood(correction.matcherFood, correction.language) + ', ' + formatConfidence(correction.matcherConfidence) : 'Nothing'},
  {key: 'language', label: 'Language', width: 100, importance: 'secondary', filter: 'options'},
];

interface NameForm {
  language: string;
}

// Adopting a correction teaches this instance's catalogue; existing ingredients follow in a relink run.
export const UserCorrectionsScreen = () => {
  const corrections = useCollection(NutritionReportsApi.userCorrections);
  const runner = useActionRunner(corrections.reload);
  const languages = useCatalogueLanguages();
  const [naming, setNaming] = useState<UserCorrection>();

  const rowActions = useMemo<RowAction<UserCorrection>[]>(() => [
    {
      label: 'Add as name of this food',
      icon: <TranslateIcon fontSize="small" />,
      hidden: (correction) => correction.food === null,
      onRun: setNaming,
    },
    {
      label: 'Mark as no food',
      icon: <BlockIcon fontSize="small" />,
      hidden: (correction) => correction.food !== null,
      confirm: (correction) => 'Never link "' + correction.name + '" to any food?',
      onRun: (correction) => runner.run('"' + correction.name + '" is no food',
          () => NameRulesApi.add(correction.name, 'NOT_A_FOOD', null)),
    },
  ], [runner]);

  const addName = async (form: NameForm) => {
    const food = naming?.food;
    if (naming && food && await runner.run('Added "' + naming.name + '"; preview a relink run for existing ingredients',
        () => CatalogueApi.addName(food.id, form.language, naming.name))) {
      setNaming(undefined);
    }
  };

  return (
    <>
      <CollectionScreen
        title="User corrections"
        fields={fields}
        data={corrections}
        getRowId={(correction) => [correction.name, correction.language, correction.food?.id].join('|')}
        detailsTitle={(correction) => correction.name}
        emptyMessage="The matcher agrees with every link users made"
        header={
          <Alert severity="info" sx={{mb: 2}}>
            Carry corrections many users made into the curation of the next dataset release as well, so every
            instance learns them.
          </Alert>
        }
        rowActions={rowActions}
      />
      <EntityFormDialog<NameForm>
        open={!!naming}
        title={'Add "' + (naming?.name ?? '') + '" as a name of ' + describeFood(naming?.food ?? null, naming?.language)}
        fields={[nameLanguageField<NameForm>(languages)]}
        initialValues={{language: naming?.language ?? ''}}
        submitLabel="Add name"
        onClose={() => setNaming(undefined)}
        onSubmit={addName}
      />
    </>
  );
};
