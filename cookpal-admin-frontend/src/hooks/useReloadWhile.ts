import {useEffect} from 'react';

const POLL_MILLIS = 2000;

/** Follows work on the server: depends on the answer itself, so each one that still says "running" asks again. */
export function useReloadWhile(running: boolean, answer: unknown, reload: () => void) {
  useEffect(() => {
    if (!running) {
      return undefined;
    }
    const timer = setTimeout(reload, POLL_MILLIS);
    return () => clearTimeout(timer);
  }, [running, answer, reload]);
}
