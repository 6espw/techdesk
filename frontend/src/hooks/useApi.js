import { useCallback, useEffect, useRef, useState } from 'react';
import { MUTATION_EVENT } from '../api/client.js';

/**
 * Loads data when the component mounts and whenever `deps` change.
 *
 * Optional automatic refresh (used by dashboards, lists and the notification counter):
 * - `refreshInterval` (ms): reloads quietly in the background, only while the tab is visible,
 *   and once immediately when the tab becomes visible again;
 * - `refreshOnMutation`: reloads after any successful POST/PUT/DELETE of this app.
 * Background refreshes never show a loading state and keep the last data if they fail.
 *
 * @param {(signal: AbortSignal) => Promise<any>} loader function that calls the API
 * @param {Array} deps values that should trigger a reload
 * @param {{refreshInterval?: number, refreshOnMutation?: boolean}} [options]
 * @returns {{data: any, error: Error|null, loading: boolean, reload: () => void, refresh: () => void}}
 */
export function useApi(loader, deps, { refreshInterval = 0, refreshOnMutation = refreshInterval > 0 } = {}) {
  const [state, setState] = useState({ data: null, error: null, loading: true });
  const [reloadCount, setReloadCount] = useState(0);
  const loaderRef = useRef(loader);
  const backgroundRequest = useRef(null);

  useEffect(() => {
    loaderRef.current = loader;
  });

  useEffect(() => {
    const controller = new AbortController();
    // Keep the previous data while reloading, so tables do not flicker between pages.
    setState((previous) => ({ ...previous, error: null, loading: true }));

    loaderRef.current(controller.signal).then(
      (data) => setState({ data, error: null, loading: false }),
      (error) => {
        if (error.name !== 'AbortError') {
          setState({ data: null, error, loading: false });
        }
      },
    );
    return () => controller.abort();
    // `deps` decide when to load again; the latest loader is always used.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, reloadCount]);

  const reload = useCallback(() => setReloadCount((count) => count + 1), []);

  /** Quiet background reload; skipped while a previous one is still running. */
  const refresh = useCallback(() => {
    if (backgroundRequest.current) {
      return;
    }
    const controller = new AbortController();
    backgroundRequest.current = controller;
    loaderRef.current(controller.signal)
      .then((data) => setState({ data, error: null, loading: false }), () => {})
      .finally(() => {
        if (backgroundRequest.current === controller) {
          backgroundRequest.current = null;
        }
      });
  }, []);

  useEffect(() => () => backgroundRequest.current?.abort(), []);

  useEffect(() => {
    if (!refreshInterval) {
      return undefined;
    }
    const timer = setInterval(() => {
      if (document.visibilityState === 'visible') {
        refresh();
      }
    }, refreshInterval);
    const onVisibilityChange = () => document.visibilityState === 'visible' && refresh();
    document.addEventListener('visibilitychange', onVisibilityChange);
    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', onVisibilityChange);
    };
  }, [refreshInterval, refresh]);

  useEffect(() => {
    if (!refreshOnMutation) {
      return undefined;
    }
    window.addEventListener(MUTATION_EVENT, refresh);
    return () => window.removeEventListener(MUTATION_EVENT, refresh);
  }, [refreshOnMutation, refresh]);

  return { ...state, reload, refresh };
}
