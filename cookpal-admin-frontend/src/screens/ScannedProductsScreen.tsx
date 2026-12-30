import DeleteIcon from '@mui/icons-material/Delete';
import EditIcon from '@mui/icons-material/Edit';
import LayersClearIcon from '@mui/icons-material/LayersClear';
import PublicIcon from '@mui/icons-material/Public';
import {Stack, TextField, Typography} from '@mui/material';
import {useMemo, useState} from 'react';
import {ProductProgress, ProductSizes, ScannedProduct, ScannedProducts, ScannedProductsApi} from '../api';
import {CollectionScreen} from '../components/collection/CollectionScreen';
import {FieldDefinition, RowAction} from '../components/collection/types';
import {foodName} from '../components/foodLabels';
import {ProductSizesDialog} from '../components/ProductSizesDialog';
import {portionLabel, unitOf} from '../components/productSizes';
import {TabbedScreen} from '../components/TabbedScreen';
import {ActionRunner, useActionRunner} from '../hooks/useActionRunner';
import {AsyncData, useAsyncData} from '../hooks/useAsyncData';

const TABS: {progress: ProductProgress, label: string, empty: string}[] = [
  {progress: 'WAITING', label: 'Waiting', empty: 'No product is waiting for more households'},
  {progress: 'DIFFERENT_NAMES', label: 'Different names', empty: 'No products with different names'},
  {progress: 'SHARED', label: 'Shared', empty: 'No product is shared yet'},
];

const fieldsFor = (progress: ProductProgress, confirmations: number): FieldDefinition<ScannedProduct>[] => [
  {key: 'name', label: 'Name', width: 210},
  {key: 'barcode', label: 'Barcode', width: 140},
  {
    key: 'linkedFood',
    label: 'Values',
    importance: 'reference',
    value: ({linkedFood}) => linkedFood ? 'Linked: ' + foodName(linkedFood) : 'From the package',
  },
  {key: 'energyKcal', label: 'kcal per 100 g or ml', kind: 'number', width: 150, importance: 'secondary',
    value: ({nutrients}) => nutrients.energyKcal},
  {key: 'portion', label: 'Portion size', width: 190, value: portionLabel},
  {key: 'packageSize', label: 'Package', width: 100,
    value: (product) => product.packageSize ? `${product.packageSize} ${unitOf(product)}` : undefined},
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
  const [sizing, setSizing] = useState<ScannedProduct>();
  const confirmations = loaded.data?.confirmations;
  const fields = useMemo(() => fieldsFor(tab.progress, confirmations ?? 0), [tab.progress, confirmations]);
  const products = useMemo(() => ({
    ...loaded,
    data: (loaded.data?.products ?? []).filter((product) => product.progress === tab.progress),
  }), [loaded, tab.progress]);

  const saveSizes = async (product: ScannedProduct, sizes: ProductSizes) => {
    if (await runner.run('Changed the sizes of ' + product.name, () => ScannedProductsApi.setSizes(product.id, sizes))) {
      setSizing(undefined);
    }
  };

  const rowActions = useMemo<RowAction<ScannedProduct>[]>(() => tab.progress === 'SHARED' ? [
    {label: 'Edit sizes', icon: <EditIcon fontSize="small" />, onRun: setSizing},
    {
      label: 'Remove portion size',
      icon: <LayersClearIcon fontSize="small" />,
      hidden: ({portion}) => portion === null,
      confirm: (product) => 'Remove the portion size of "' + product.name + '" for everybody? The package size stays, and so does ' +
        'the size of anyone who set their own.',
      onRun: (product) => runner.run('Removed the portion size of ' + product.name,
          () => ScannedProductsApi.setSizes(product.id, {packageSize: product.packageSize, portion: null})),
    },
    {
      label: 'Delete product',
      icon: <DeleteIcon fontSize="small" />,
      color: 'error',
      confirm: (product) => 'Delete "' + product.name + '" for everybody? Diaries keep what was eaten. Dishes cooked with it count ' +
        'average values instead. It is shared again once enough households have a version of their own.',
      onRun: (product) => runner.run('Deleted ' + product.name, () => ScannedProductsApi.delete(product.id)),
    },
  ] : [{
    label: 'Share now',
    icon: <PublicIcon fontSize="small" />,
    confirm: (product) => 'Show "' + product.name + '" to everybody who scans ' + product.barcode + '?',
    onRun: (product) => runner.run('Shared ' + product.name, () => ScannedProductsApi.shareNow(product.id)),
  }], [runner, tab.progress]);

  return (
    <>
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
      <ProductSizesDialog product={sizing} onSave={saveSizes} onClose={() => setSizing(undefined)} />
    </>
  );
};

/** What people entered for barcodes, and when everybody sees it. Never says who entered one. */
export const ScannedProductsScreen = () => {
  const loaded = useAsyncData<ScannedProducts | undefined>(ScannedProductsApi.getAll, undefined);
  return <TabbedScreen tabs={TABS.map((tab) => (
    {key: tab.progress.toLowerCase(), label: tab.label, element: <Products key={tab.progress} tab={tab} loaded={loaded} />}
  ))} />;
};
