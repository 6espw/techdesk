import { useRef, useState } from 'react';

const controlStyles = `block rounded-md border border-line bg-surface px-3 text-sm text-ink
  placeholder:text-slate-400 focus:border-primary focus:outline-none transition-colors hover:border-slate-400/60 focus:ring-4 focus:ring-primary/15
  aria-[invalid=true]:border-crimson disabled:bg-canvas disabled:text-muted`;

/** Full width by default; a width class passed by the caller (e.g. "w-auto") replaces it. */
function controlClasses(className) {
  const width = /(^|\s)w-/.test(className) ? '' : 'w-full';
  return `${controlStyles} ${width}`;
}

export function Field({ label, htmlFor, error, hint, children, className = '' }) {
  return (
    <div className={className}>
      <label htmlFor={htmlFor} className="mb-1.5 block text-sm font-medium text-ink">{label}</label>
      {children}
      {error
        ? <p className="mt-1 text-sm text-crimson">{error}</p>
        : hint && <p className="mt-1 text-xs text-muted">{hint}</p>}
    </div>
  );
}

export function Input({ error, className = '', ...props }) {
  return <input className={`${controlClasses(className)} h-10 ${className}`} aria-invalid={Boolean(error)} {...props} />;
}

export function Select({ error, className = '', children, ...props }) {
  return (
    <select className={`${controlClasses(className)} h-10 pr-8 ${className}`} aria-invalid={Boolean(error)} {...props}>
      {children}
    </select>
  );
}

export function Textarea({ error, className = '', ...props }) {
  return <textarea className={`${controlClasses(className)} py-2 ${className}`} aria-invalid={Boolean(error)} {...props} />;
}

export function Checkbox({ label, ...props }) {
  return (
    <label className="inline-flex items-center gap-2 text-sm text-ink">
      <input type="checkbox" className="h-4 w-4 rounded border-line accent-primary" {...props} />
      {label}
    </label>
  );
}

/**
 * Form state helper: `values`, a change handler per field, and the error of the last submit.
 * `submit(action)` runs an async API call and keeps track of `busy` and `error`.
 */
// eslint-disable-next-line react-refresh/only-export-components -- form hook lives next to its fields
export function useForm(initialValues) {
  const [values, setValues] = useState(initialValues);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  // Ignores a second submit (double click, Enter) while the first request is still running.
  const inFlight = useRef(false);

  const bind = (name) => ({
    id: name,
    name,
    value: values[name] ?? '',
    onChange: (event) => {
      const { type, checked, value } = event.target;
      setValues((previous) => ({ ...previous, [name]: type === 'checkbox' ? checked : value }));
    },
    error: error?.fieldErrors?.[name],
  });

  async function submit(action) {
    if (inFlight.current) {
      return undefined;
    }
    inFlight.current = true;
    setBusy(true);
    setError(null);
    try {
      return await action();
    } catch (caught) {
      setError(caught);
      return undefined;
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  return { values, setValues, bind, submit, busy, error, fieldError: (name) => error?.fieldErrors?.[name] };
}
