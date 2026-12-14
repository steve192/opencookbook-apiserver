import {useEffect, useState} from 'react';

/** Long enough to finish typing a word, short enough not to feel slow. */
export const TYPING_DELAY_MILLIS = 300;

/** The value once it held still for the delay, so typing does not send a request per key. */
export function useDebounced<T>(value: T, delayMillis = TYPING_DELAY_MILLIS): T {
  const [settled, setSettled] = useState(value);
  useEffect(() => {
    const timer = setTimeout(() => setSettled(value), delayMillis);
    return () => clearTimeout(timer);
  }, [value, delayMillis]);
  return settled;
}
