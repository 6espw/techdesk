import { useCallback, useEffect, useRef } from 'react';
import { useBlocker } from 'react-router';

/**
 * Warns before unsaved changes are lost: the browser's own prompt when closing or reloading the
 * tab, and a `blocker` for in-app navigation. Render <UnsavedChangesDialog blocker={...} /> with it.
 * Call `allowNavigation()` right before navigating away after a successful save.
 */
export function useUnsavedChanges(dirty) {
  const allowed = useRef(false);
  const allowNavigation = useCallback(() => {
    allowed.current = true;
  }, []);

  useEffect(() => {
    if (!dirty) {
      return undefined;
    }
    const onBeforeUnload = (event) => {
      event.preventDefault();
      event.returnValue = '';
    };
    window.addEventListener('beforeunload', onBeforeUnload);
    return () => window.removeEventListener('beforeunload', onBeforeUnload);
  }, [dirty]);

  // Only block when leaving the page (not for query-string changes on the same page).
  const blocker = useBlocker(({ currentLocation, nextLocation }) => dirty && !allowed.current
    && currentLocation.pathname !== nextLocation.pathname);
  return { blocker, allowNavigation };
}
