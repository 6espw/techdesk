import { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router';
import { search } from '../api/searchApi.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { useApi } from '../hooks/useApi.js';
import { isStaff, label } from '../utils/format.js';
import Icon from './Icon.jsx';
import { Modal } from './Modal.jsx';

const PAGES = [
  { label: 'Dashboard', to: '/dashboard', icon: 'dashboard', staff: true },
  { label: 'Tickets', to: '/tickets', icon: 'ticket' },
  { label: 'Report a problem (new ticket)', to: '/tickets/new', icon: 'plus' },
  { label: 'Assets', to: '/assets', icon: 'asset' },
  { label: 'Notifications', to: '/inbox', icon: 'bell' },
  { label: 'Users', to: '/users', icon: 'users', admin: true },
];

function isSearchable(query) {
  return query.length >= 2 || /^#?\d+$/.test(query);
}

/** Turns the grouped API result into one flat, keyboard-navigable list. */
function toItems(result) {
  return [
    ...result.tickets.map((ticket) => ({
      group: 'Tickets', key: `t${ticket.id}`, icon: 'ticket', to: `/tickets/${ticket.id}`,
      title: `#${ticket.id} ${ticket.title}`, detail: `${label(ticket.status)} · ${label(ticket.priority)}`,
    })),
    ...result.assets.map((asset) => ({
      group: 'Assets', key: `a${asset.id}`, icon: asset.networkMatch ? 'network' : 'asset', to: `/assets/${asset.id}`,
      title: `${asset.assetTag} ${asset.name}`,
      detail: asset.networkMatch ? `Network: ${asset.networkMatch}` : `${label(asset.assetType)} · ${label(asset.status)}`,
    })),
    ...result.users.map((person) => ({
      group: 'Users', key: `u${person.id}`, icon: 'user', to: `/users?search=${encodeURIComponent(person.email)}`,
      title: person.fullName, detail: `${person.email} · ${label(person.role)}${person.active ? '' : ' · inactive'}`,
    })),
  ];
}

/**
 * Global search (Ctrl+K / Cmd+K). Waits 250 ms after typing before asking the server; the
 * backend only returns what the current user may see. Arrow keys move, Enter opens.
 */
export default function CommandPalette({ onClose }) {
  const navigate = useNavigate();
  const { user } = useAuth();
  const [query, setQuery] = useState('');
  const [debounced, setDebounced] = useState('');
  const [active, setActive] = useState(0);

  useEffect(() => {
    const timer = setTimeout(() => setDebounced(query.trim()), 250);
    return () => clearTimeout(timer);
  }, [query]);

  const results = useApi(
    (signal) => (isSearchable(debounced) ? search(debounced, signal) : Promise.resolve(null)),
    [debounced],
  );

  const items = useMemo(() => {
    if (!isSearchable(debounced)) {
      return PAGES
        .filter((page) => (!page.staff || isStaff(user)) && (!page.admin || user.role === 'ADMIN'))
        .filter((page) => page.label.toLowerCase().includes(query.trim().toLowerCase()))
        .map((page) => ({ group: 'Go to', key: page.to, icon: page.icon, to: page.to, title: page.label }));
    }
    return results.data ? toItems(results.data) : [];
  }, [debounced, query, results.data, user]);

  const activeIndex = Math.min(active, Math.max(items.length - 1, 0));

  function open(item) {
    onClose();
    navigate(item.to);
  }

  function onKeyDown(event) {
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      const step = event.key === 'ArrowDown' ? 1 : -1;
      setActive((activeIndex + step + items.length) % Math.max(items.length, 1));
    } else if (event.key === 'Enter' && items[activeIndex]) {
      event.preventDefault();
      open(items[activeIndex]);
    }
  }

  const searching = isSearchable(debounced) && results.loading;
  const waiting = query.trim() !== debounced;

  return (
    <Modal title="Search TechDesk" onClose={onClose} width="max-w-xl">
      <div className="relative">
        <Icon name="search" className="pointer-events-none absolute left-3 top-3 h-4 w-4 text-muted" />
        <input
          type="search"
          autoFocus
          value={query}
          onChange={(event) => { setQuery(event.target.value); setActive(0); }}
          onKeyDown={onKeyDown}
          placeholder="Tickets, assets, IP or MAC address, users…"
          className="h-10 w-full rounded-md border border-line bg-surface pl-9 pr-3 text-sm text-ink placeholder:text-muted focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20"
          role="combobox"
          aria-expanded="true"
          aria-controls="palette-results"
          aria-activedescendant={items[activeIndex] ? `palette-${items[activeIndex].key}` : undefined}
          aria-label="Search"
        />
      </div>

      <div className="mt-3 max-h-[min(60vh,26rem)] overflow-y-auto" aria-live="polite">
        {(searching || waiting) && isSearchable(query.trim()) && items.length === 0 && (
          <p className="py-6 text-center text-sm text-muted">Searching…</p>
        )}
        {results.error && <p className="py-6 text-center text-sm text-crimson">{results.error.message}</p>}
        {!searching && !waiting && !results.error && items.length === 0 && (
          <p className="py-6 text-center text-sm text-muted">No results for “{query.trim()}”.</p>
        )}
        <ul id="palette-results" role="listbox" aria-label="Search results">
          {items.map((item, index) => (
            <li key={item.key} role="presentation">
              {(index === 0 || items[index - 1].group !== item.group) && (
                <p className="px-2 pb-1 pt-3 text-[11px] font-semibold uppercase tracking-wide text-muted first:pt-0" role="presentation">
                  {item.group}
                </p>
              )}
              <div
                id={`palette-${item.key}`}
                role="option"
                aria-selected={index === activeIndex}
                onMouseEnter={() => setActive(index)}
                onClick={() => open(item)}
                className={`flex cursor-pointer items-center gap-3 rounded-md px-2 py-2 ${index === activeIndex ? 'bg-primary-soft' : ''}`}
              >
                <Icon name={item.icon} className={`h-4 w-4 ${index === activeIndex ? 'text-primary' : 'text-muted'}`} />
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm text-ink">{item.title}</span>
                  {item.detail && <span className="block truncate text-xs text-muted">{item.detail}</span>}
                </span>
                {index === activeIndex && <Icon name="arrowRight" className="h-3.5 w-3.5 text-primary" />}
              </div>
            </li>
          ))}
        </ul>
      </div>
      <p className="mt-3 border-t border-line pt-2.5 text-xs text-muted">
        <kbd className="font-sans">↑</kbd> <kbd className="font-sans">↓</kbd> to move · <kbd className="font-sans">Enter</kbd> to open · <kbd className="font-sans">Esc</kbd> to close
      </p>
    </Modal>
  );
}
