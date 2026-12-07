import { createContext, useCallback, useContext, useMemo, useRef, useState } from 'react';
import Icon from './Icon.jsx';

const ToastContext = createContext(null);

const TONES = {
  success: { icon: 'check', classes: 'border-success/30 text-success', label: 'Success' },
  warning: { icon: 'alert', classes: 'border-violet/40 text-violet', label: 'Warning' },
  error: { icon: 'alert', classes: 'border-crimson/40 text-crimson', label: 'Error' },
};

/**
 * Short confirmation messages in the bottom-right corner. Screen readers announce them
 * (aria-live); each disappears after a few seconds or with its close button.
 */
export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);
  const nextId = useRef(0);

  const dismiss = useCallback((id) => setToasts((list) => list.filter((toast) => toast.id !== id)), []);

  const show = useCallback((tone, message) => {
    nextId.current += 1;
    const id = nextId.current;
    setToasts((list) => [...list.slice(-3), { id, tone, message }]);
    setTimeout(() => dismiss(id), tone === 'error' ? 7000 : 4000);
  }, [dismiss]);

  const api = useMemo(() => ({
    success: (message) => show('success', message),
    warning: (message) => show('warning', message),
    error: (message) => show('error', message),
  }), [show]);

  return (
    <ToastContext.Provider value={api}>
      {children}
      <div className="pointer-events-none fixed inset-x-4 bottom-4 z-[60] flex flex-col items-end gap-2 sm:inset-x-auto sm:right-6" aria-live="polite" role="status">
        {toasts.map((toast) => {
          const tone = TONES[toast.tone];
          return (
            <div
              key={toast.id}
              className={`pointer-events-auto flex w-full max-w-sm items-start gap-2.5 rounded-lg border bg-surface px-3.5 py-3 text-sm shadow-lg ${tone.classes}`}
            >
              <Icon name={tone.icon} className="mt-0.5 h-4 w-4" />
              <p className="min-w-0 flex-1 text-ink"><span className="sr-only">{tone.label}: </span>{toast.message}</p>
              <button type="button" onClick={() => dismiss(toast.id)} className="rounded p-0.5 text-muted hover:text-ink" aria-label="Dismiss notification">
                <Icon name="close" className="h-3.5 w-3.5" />
              </button>
            </div>
          );
        })}
      </div>
    </ToastContext.Provider>
  );
}

// eslint-disable-next-line react-refresh/only-export-components
export function useToast() {
  return useContext(ToastContext);
}
