import Button from './Button.jsx';
import Icon from './Icon.jsx';

const SKELETON_WIDTHS = ['w-11/12', 'w-3/4', 'w-5/6', 'w-2/3', 'w-4/5'];

/** Placeholder bars while content loads (a spinner only for the full-screen session check). */
export function LoadingState({ label = 'Loading…', fullScreen = false, rows = 4 }) {
  if (fullScreen) {
    return (
      <div className="flex min-h-screen items-center justify-center gap-3 text-sm text-muted" role="status">
        <span className="h-4 w-4 animate-spin rounded-full border-2 border-line border-t-primary" aria-hidden="true" />
        {label}
      </div>
    );
  }
  return (
    <div className="space-y-3 p-4" role="status">
      <span className="sr-only">{label}</span>
      {Array.from({ length: rows }, (_, index) => (
        <div key={index} className={`h-4 animate-pulse rounded bg-line/70 ${SKELETON_WIDTHS[index % SKELETON_WIDTHS.length]}`} aria-hidden="true" />
      ))}
    </div>
  );
}

export function EmptyState({ icon = 'inbox', title, message, action }) {
  return (
    <div className="flex flex-col items-center px-6 py-12 text-center">
      <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-primary-soft text-primary">
        <Icon name={icon} className="h-7 w-7" />
      </span>
      <h3 className="mt-4 text-lg font-semibold text-ink">{title}</h3>
      {message && <p className="mt-1 max-w-sm text-sm text-muted">{message}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}

export function ErrorState({ error, onRetry }) {
  return (
    <div className="m-4 flex flex-wrap items-start gap-3 rounded-md border border-crimson/25 bg-crimson-soft p-4" role="alert">
      <Icon name="alert" className="mt-0.5 h-5 w-5 text-crimson" />
      <div className="min-w-0 flex-1">
        <p className="text-sm font-semibold text-crimson">Could not load data</p>
        <p className="mt-0.5 text-sm text-ink">{error?.message ?? 'The server could not be reached.'}</p>
      </div>
      {onRetry && <Button variant="secondary" size="sm" icon="refresh" onClick={onRetry}>Try again</Button>}
    </div>
  );
}

/** Inline message inside forms and dialogs. */
export function Alert({ tone = 'error', children }) {
  const styles = tone === 'error'
    ? 'border-crimson/25 bg-crimson-soft text-crimson'
    : 'border-success/25 bg-success-soft text-success';
  return (
    <div className={`flex items-start gap-2 rounded-md border px-3 py-2 text-sm ${styles}`} role={tone === 'error' ? 'alert' : 'status'}>
      <Icon name={tone === 'error' ? 'alert' : 'check'} className="mt-0.5 h-4 w-4" />
      <span>{children}</span>
    </div>
  );
}
