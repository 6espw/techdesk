import { Link } from 'react-router';
import Icon from './Icon.jsx';

/** Page title row with optional back link and action buttons. */
export function PageHeader({ title, description, actions, back }) {
  return (
    <div className="mb-8">
      {back && (
        <Link to={back.to} className="mb-2 inline-flex items-center gap-1 text-xs font-medium text-muted hover:text-primary">
          <Icon name="chevronLeft" className="h-3.5 w-3.5" />
          {back.label}
        </Link>
      )}
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h1 className="text-[32px] font-bold leading-tight tracking-tight text-ink">{title}</h1>
          {description && <p className="mt-1.5 text-base text-muted">{description}</p>}
        </div>
        {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
      </div>
    </div>
  );
}

/** White surface with an optional header. */
export function Panel({ title, actions, children, className = '', padded = true }) {
  return (
    <section className={`rounded-xl border border-line bg-surface shadow-sm ${className}`}>
      {(title || actions) && (
        <div className="flex items-center justify-between gap-3 border-b border-line px-5 py-4">
          <h2 className="text-[22px] font-semibold leading-tight tracking-tight text-ink">{title}</h2>
          {actions}
        </div>
      )}
      <div className={padded ? 'p-5' : ''}>{children}</div>
    </section>
  );
}

/** Label/value pair inside a details panel. */
export function DetailItem({ label, children }) {
  return (
    <div className="flex items-start justify-between gap-4 py-2 text-sm">
      <dt className="text-muted">{label}</dt>
      <dd className="text-right font-medium text-ink">{children}</dd>
    </div>
  );
}

// eslint-disable-next-line react-refresh/only-export-components -- shared table classes
export const tableClasses = {
  wrapper: 'overflow-x-auto',
  table: 'w-full min-w-[640px] text-left text-sm',
  head: 'border-b border-line bg-canvas text-xs font-semibold uppercase tracking-wider text-muted',
  th: 'px-4 py-3 font-semibold',
  row: 'border-b border-line transition-colors last:border-0 hover:bg-primary-soft/40',
  td: 'px-4 py-3 align-middle text-ink',
};

export function Pagination({ page, totalPages, totalElements, size, onChange }) {
  if (!totalElements) {
    return null;
  }
  const first = page * size + 1;
  const last = Math.min((page + 1) * size, totalElements);
  return (
    <div className="flex items-center justify-between gap-3 border-t border-line px-4 py-2.5 text-xs text-muted">
      <span>{first}–{last} of {totalElements}</span>
      <div className="flex items-center gap-1">
        <button
          type="button"
          className="rounded p-1.5 hover:bg-canvas disabled:opacity-40"
          onClick={() => onChange(page - 1)}
          disabled={page === 0}
          aria-label="Previous page"
        >
          <Icon name="chevronLeft" />
        </button>
        <span className="px-1">Page {page + 1} of {totalPages}</span>
        <button
          type="button"
          className="rounded p-1.5 hover:bg-canvas disabled:opacity-40"
          onClick={() => onChange(page + 1)}
          disabled={page + 1 >= totalPages}
          aria-label="Next page"
        >
          <Icon name="chevronRight" />
        </button>
      </div>
    </div>
  );
}

/** Circle with a person's initials. */
export function Avatar({ name, size = 'h-7 w-7 text-[11px]' }) {
  const initials = (name ?? '?').split(' ').map((part) => part[0]).slice(0, 2).join('').toUpperCase();
  return (
    <span className={`inline-flex shrink-0 items-center justify-center rounded-full bg-primary-soft font-semibold text-primary ${size}`} aria-hidden="true">
      {initials}
    </span>
  );
}
