/** A part of a whole as a rounded percentage, "40 %"; "-" when there is no whole. */
export const percentOf = (part: number, whole: number) => whole > 0 ? Math.round(part / whole * 100) + ' %' : '-';

/** A tile hint such as "40 % of all"; none when there is no whole to be a share of. */
export const shareOf = (part: number, whole: number, of: string) =>
  whole > 0 ? percentOf(part, whole) + ' of ' + of : undefined;
