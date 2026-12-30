import {PortionKind, ScannedProduct} from '../api';

export const PORTION_LABELS: Record<PortionKind, string> = {
  PIECE: 'By the piece',
  SLICE: 'By the slice',
  BAR: 'By the bar',
  PORTION: 'By the serving',
  PACKAGE: 'The whole package',
  WEIGHED: 'Always different',
};

/** Those that need an amount of their own. */
export const SIZED_KINDS: PortionKind[] = ['PIECE', 'SLICE', 'BAR', 'PORTION'];

export const unitOf = ({unit}: ScannedProduct): string => unit === 'GRAM' ? 'g' : 'ml';

/** "By the piece, 12.5 g"; undefined where nobody said. */
export const portionLabel = (product: ScannedProduct): string | undefined => {
  const {portion} = product;
  return portion ? PORTION_LABELS[portion.kind] + (portion.amount ? `, ${portion.amount} ${unitOf(product)}` : '') : undefined;
};
