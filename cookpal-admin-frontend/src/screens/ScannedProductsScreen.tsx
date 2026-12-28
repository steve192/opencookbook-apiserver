import PublicIcon from '@mui/icons-material/Public';
import {Stack, TextField, Typography} from '@mui/material';
import {useMemo, useState} from 'react';
import {ProductProgress, ScannedProduct, ScannedProducts, ScannedProductsApi} from '../api';
import {CollectionScreen} from '../components/collection/CollectionScreen';
import {FieldDefinition, RowAction} from '../components/collection/types';
import {foodName} from '../components/foodLabels';
import {TabbedScreen} from '../components/TabbedScreen';
import {ActionRunner, useActionRunner} from '../hooks/useActionRunner';
import {AsyncData, useAsyncData} from '../hooks/useAsyncData';

const TABS: {progress: ProductProgress, label: string, empty: string}[] = [
  {progress: 'WAITING', label: 'Waiting', empty: 'No product is waiting for more households'},
  {progress: 'DIFFERENT_NAMES', label: 'Different names', empty: 'No products with different names'},
  {progress: 'SHARED', label: 'Shared', empty: 'No product is shared yet'},
];

const fieldsFor = (progress: ProductProgress, confirmations: number): FieldDefinition<ScannedProduct>[] => [
  {key: 'name', label: 'Name', width: 260},
  {key: 'barcode', label: 'Barcode', width: 160},
  {
    key: 'linkedFood',
    label: 'Values',
    width: 260,
    value: ({linkedFood}) => linkedFood ? 'Linked: ' + foodName(linkedFood) : 'From the package',
  },
  {key: 'energyKcal', label: 'kcal per 100 g or ml', kind: 'number', width: 160,
    value: ({nutrients}) => nutrients.energyKcal},
  ...(progress === 'SHARED' ? [] : [{
    key: 'households',
    label: 'Matching entries',
    width: 130,
    value: ({households}) => `${households} of ${confirmations}`,
  } satisfies FieldDefinition<ScannedProduct>]),
  {key: 'protein', label: 'Protein', kind: 'number', importance: 'reference',
    value: ({nutrients}) => nutrients.protein},
  {key: 'carbohydrates', label: 'Carbohydrates', kind: 'number', importance: 'reference',
    value: ({nutrients}) => nutrients.carbohydrates},
  {key: 'sugar', label: 'Sugar', kind: 'number', importance: 'reference', value: ({nutrients}) => nutrients.sugar},
  {key: 'fat', label: 'Fat', kind: 'number', importance: 'reference', value: ({nutrients}) => nutrients.fat},
  {key: 'saturatedFat', label: 'Saturated fat', kind: 'number', importance: 'reference',
    value: ({nutrients}) => nutrients.saturatedFat},
  {key: 'fibre', label: 'Fibre', kind: 'number', importance: 'reference', value: ({nutrients}) => nutrients.fibre},
  {key: 'salt', label: 'Salt', kind: 'number', importance: 'reference', value: ({nutrients}) => nutrients.salt},
];

const MAX_HOUSEHOLDS = 100;

const ConfirmationsField = ({confirmations, runner}: {confirmations: number, runner: ActionRunner}) => {
  const [typed, setTyped] = useState(String(confirmations));
  const households = Number(typed);
  const valid = Number.isInteger(households) && households >= 1 && households <= MAX_HOUSEHOLDS;

  const save = () => {
    if (!valid) {
      setTyped(String(confirmations));
    } else if (households !== confirmations) {
      runner.run('Products are now shared after ' + (households === 1 ? '1 household' : households + ' households'),
          () => ScannedProductsApi.setConfirmations(households));
    }
  };

  return (
    <TextField size="small" type="number" label="Households needed" value={typed} error={!valid}
      sx={{width: 190}} slotProps={{htmlInput: {min: 1, max: MAX_HOUSEHOLDS}}}
      onChange={(event) => setTyped(event.target.value)} onBlur={save}
      onKeyDown={(event) => event.key === 'Enter' && save()} />
  );
};

const Products = (props: {tab: typeof TABS[number], loaded: AsyncData<ScannedProducts | undefined>}) => {
  const {tab, loaded} = props;
  const runner = useActionRunner(loaded.reload);
  const confirmations = loaded.data?.confirmations;
  const fields = useMemo(() => fieldsFor(tab.progress, confirmations ?? 0), [tab.progress, confirmations]);
  const products = useMemo(() => ({
    ...loaded,
    data: (loaded.data?.products ?? []).filter((product) => product.progress === tab.progress),
  }), [loaded, tab.progress]);

  const rowActions = useMemo<RowAction<ScannedProduct>[]>(() => tab.progress === 'SHARED' ? [] : [{
    label: 'Share now',
    icon: <PublicIcon fontSize="small" />,
    confirm: (product) => 'Show "' + product.name + '" to everybody who scans ' + product.barcode + '?',
    onRun: (product) => runner.run('Shared ' + product.name, () => ScannedProductsApi.shareNow(product.id)),
  }], [runner, tab.progress]);

  return (
    <CollectionScreen
      title="Scanned products"
      header={
        <Stack direction="row" spacing={2} sx={{mb: 2, mt: 1, alignItems: 'center', flexWrap: 'wrap', rowGap: 1}}>
          {confirmations !== undefined &&
            <ConfirmationsField key={confirmations} confirmations={confirmations} runner={runner} />}
          <Typography variant="body2" color="text.secondary">
            A product becomes visible to everybody once this many households have added it with the same values. Until
            then, only the person who added it and their household can see it.
          </Typography>
        </Stack>
      }
      fields={fields}
      data={products}
      getRowId={(product) => product.id}
      detailsTitle={(product) => product.name}
      rowActions={rowActions}
      emptyMessage={tab.empty}
    />
  );
};

/** What people entered for barcodes, and when everybody sees it. Never says who entered one. */
export const ScannedProductsScreen = () => {
  const loaded = useAsyncData<ScannedProducts | undefined>(ScannedProductsApi.getAll, undefined);
  return <TabbedScreen tabs={TABS.map((tab) => (
    {key: tab.progress.toLowerCase(), label: tab.label, element: <Products key={tab.progress} tab={tab} loaded={loaded} />}
  ))} />;
};
