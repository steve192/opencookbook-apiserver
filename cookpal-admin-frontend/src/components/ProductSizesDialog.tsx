import {PortionKind, ProductSizes, ScannedProduct} from '../api';
import {EntityFormDialog} from './form/EntityFormDialog';
import {FormFieldDefinition} from './form/types';
import {PORTION_LABELS, SIZED_KINDS, unitOf} from './productSizes';

type SizesForm = {
  kind: PortionKind | null,
  amount: number | null,
  packageSize: number | null,
};

const isSized = ({kind}: SizesForm) => kind !== null && SIZED_KINDS.includes(kind);

const fieldsIn = (unit: string): FormFieldDefinition<SizesForm>[] => [
  {name: 'kind', label: 'Usually eaten', type: 'select',
    options: [{value: '', label: 'Not set'}, ...Object.entries(PORTION_LABELS).map(([value, label]) => ({value, label}))]},
  {name: 'amount', label: `Size of one (${unit})`, type: 'number', required: true, visible: isSized},
  {name: 'packageSize', label: `Package size (${unit})`, type: 'number', required: ({kind}) => kind === 'PACKAGE'},
];

/** Changes the sizes everybody sees. */
export const ProductSizesDialog = (props: {
  /** Closed without one. */
  product: ScannedProduct | undefined,
  onSave: (product: ScannedProduct, sizes: ProductSizes) => Promise<void>,
  onClose: () => void,
}) => {
  const {product} = props;
  return (
    <EntityFormDialog<SizesForm>
      open={!!product}
      title={'Sizes of ' + (product?.name ?? '')}
      fields={fieldsIn(product ? unitOf(product) : '')}
      initialValues={{
        kind: product?.portion?.kind ?? null, amount: product?.portion?.amount ?? null, packageSize: product?.packageSize ?? null,
      }}
      onClose={props.onClose}
      onSubmit={(values) => props.onSave(product!, {
        packageSize: values.packageSize,
        portion: values.kind && {kind: values.kind, amount: isSized(values) ? values.amount : null},
      })}
    />
  );
};
