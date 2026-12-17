const UNITS = ['B', 'KB', 'MB', 'GB', 'TB'];

/** A size in the largest unit that keeps it at 1 or more, "1.4 GB". */
export function formatBytes(bytes: number): string {
  let value = bytes;
  let unit = 0;
  while (value >= 1024 && unit < UNITS.length - 1) {
    value /= 1024;
    unit++;
  }
  return value.toLocaleString(undefined, {maximumFractionDigits: unit === 0 ? 0 : 1}) + ' ' + UNITS[unit];
}
