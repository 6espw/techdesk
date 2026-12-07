import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router';
import { useAuth } from '../auth/AuthContext.jsx';
import { label } from '../utils/format.js';
import CommandPalette from './CommandPalette.jsx';
import Icon from './Icon.jsx';
import { InboxProvider, useInbox } from './InboxContext.jsx';
import { Avatar } from './Layout.jsx';
import NotificationBell from './NotificationBell.jsx';
import ThemeSwitch from './ThemeSwitch.jsx';

const NAVIGATION = [
  { to: '/dashboard', label: 'Dashboard', icon: 'dashboard', roles: ['ADMIN', 'TECHNICIAN'] },
  { to: '/tickets', label: 'Tickets', icon: 'ticket' },
  { to: '/assets', label: 'Assets', icon: 'asset' },
  { to: '/inbox', label: 'Notifications', icon: 'bell', badge: true },
  { to: '/users', label: 'Users', icon: 'users', roles: ['ADMIN'] },
  { to: '/notifications', label: 'E-mail delivery', icon: 'mail', roles: ['ADMIN'] },
];
const SIDEBAR_KEY = 'techdesk.sidebar';

function readCollapsed() {
  try {
    return localStorage.getItem(SIDEBAR_KEY) === 'collapsed';
  } catch {
    return false;
  }
}

function Brand({ compact = false }) {
  return (
    <div className="flex items-center gap-2.5">
      <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-primary-solid text-sm font-bold text-white shadow-md shadow-black/30">TD</span>
      <span className={`leading-tight ${compact ? 'lg:sr-only' : ''}`}>
        <span className="block text-base font-bold text-white">TechDesk</span>
        <span className="block text-xs text-slate-400">IT Service Management</span>
      </span>
    </div>
  );
}

/** Navy sidebar (collapsible on desktop, a drawer on small screens), header and page content. */
export default function AppLayout() {
  return (
    <InboxProvider>
      <Shell />
    </InboxProvider>
  );
}

function Shell() {
  const { user, logout } = useAuth();
  const { unread } = useInbox();
  const navigate = useNavigate();
  const location = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(readCollapsed);
  const [paletteOpen, setPaletteOpen] = useState(false);
  const items = NAVIGATION.filter((item) => !item.roles || item.roles.includes(user.role));

  // Close the mobile drawer after navigating.
  useEffect(() => setMenuOpen(false), [location.pathname]);

  useEffect(() => {
    const onKeyDown = (event) => {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault();
        setPaletteOpen((open) => !open);
      } else if (event.key === 'Escape') {
        setMenuOpen(false);
      }
    };
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, []);

  function toggleCollapsed() {
    setCollapsed((value) => {
      try {
        localStorage.setItem(SIDEBAR_KEY, value ? 'expanded' : 'collapsed');
      } catch {
        // not saved: only lasts for this page view
      }
      return !value;
    });
  }

  async function handleLogout() {
    await logout();
    navigate('/login', { replace: true });
  }

  const hideWhenCollapsed = collapsed ? 'lg:sr-only' : '';

  return (
    <div className={`min-h-screen transition-[padding] duration-200 ${collapsed ? 'lg:pl-16' : 'lg:pl-60'}`}>
      <a href="#main" className="sr-only z-50 rounded bg-surface px-3 py-2 text-sm focus:not-sr-only focus:fixed focus:left-3 focus:top-3">
        Skip to content
      </a>

      <aside
        className={`fixed inset-y-0 left-0 z-40 flex w-60 flex-col bg-navy transition-[transform,width] duration-200 lg:translate-x-0
          ${collapsed ? 'lg:w-16' : ''} ${menuOpen ? 'translate-x-0' : '-translate-x-full'}`}
        aria-label="Main navigation"
      >
        <div className={`flex h-16 items-center ${collapsed ? 'px-5 lg:justify-center lg:px-0' : 'px-5'}`}>
          <Brand compact={collapsed} />
        </div>

        <nav className="flex-1 space-y-0.5 overflow-y-auto px-3 py-4">
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              title={collapsed ? item.label : undefined}
              className={({ isActive }) => `relative flex items-center gap-3 rounded-lg px-3 py-2.5 text-[15px] font-medium transition-all duration-150
                ${collapsed ? 'lg:justify-center lg:px-0' : ''}
                ${isActive
                  ? 'bg-primary-solid text-white shadow-md shadow-black/30'
                  : 'text-slate-300 hover:translate-x-0.5 hover:bg-navy-light hover:text-white'}`}
            >
              <Icon name={item.icon} className="h-5 w-5" />
              <span className={`flex-1 ${hideWhenCollapsed}`}>{item.label}</span>
              {item.badge && unread > 0 && (
                <span
                  className={`rounded-full bg-crimson-solid px-1.5 text-[11px] font-bold leading-5 text-white ${collapsed ? 'lg:absolute lg:right-1.5 lg:top-1' : ''}`}
                  aria-label={`${unread} unread`}
                >
                  {unread > 99 ? '99+' : unread}
                </span>
              )}
            </NavLink>
          ))}
        </nav>

        <div className="border-t border-white/10 p-3">
          <div className={`flex items-center gap-3 px-2 py-2 ${collapsed ? 'lg:justify-center lg:px-0' : ''}`} title={collapsed ? user.fullName : undefined}>
            <Avatar name={user.fullName} size="h-8 w-8 text-xs" />
            <div className={`min-w-0 flex-1 ${hideWhenCollapsed}`}>
              <p className="truncate text-sm font-medium text-white">{user.fullName}</p>
              <p className="truncate text-xs text-slate-400">{label(user.role)}</p>
            </div>
          </div>
          <button
            type="button"
            onClick={handleLogout}
            title={collapsed ? 'Sign out' : undefined}
            className={`mt-1 flex w-full items-center gap-3 rounded-md px-3 py-2 text-sm text-slate-300 transition-colors hover:bg-navy-light hover:text-white ${collapsed ? 'lg:justify-center lg:px-0' : ''}`}
          >
            <Icon name="logout" className="h-[18px] w-[18px]" />
            <span className={hideWhenCollapsed}>Sign out</span>
          </button>
          <button
            type="button"
            onClick={toggleCollapsed}
            className={`mt-1 hidden w-full items-center gap-3 rounded-md px-3 py-2 text-sm text-slate-400 transition-colors hover:bg-navy-light hover:text-white lg:flex ${collapsed ? 'lg:justify-center lg:px-0' : ''}`}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            aria-expanded={!collapsed}
            title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            <Icon name="sidebar" className="h-[18px] w-[18px]" />
            <span className={hideWhenCollapsed}>Collapse</span>
          </button>
        </div>
      </aside>

      {menuOpen && <div className="fixed inset-0 z-30 bg-navy/50 lg:hidden" onClick={() => setMenuOpen(false)} aria-hidden="true" />}

      <header className="sticky top-0 z-20 flex h-16 items-center shadow-sm gap-2 border-b border-line bg-surface px-3 sm:gap-3 sm:px-6 lg:px-8">
        <button
          type="button"
          onClick={() => setMenuOpen(true)}
          className="rounded-md p-2 text-muted hover:bg-canvas hover:text-ink lg:hidden"
          aria-label="Open menu"
          aria-expanded={menuOpen}
        >
          <Icon name="menu" className="h-5 w-5" />
        </button>
        <button
          type="button"
          onClick={() => setPaletteOpen(true)}
          className="flex h-10 min-w-0 flex-1 items-center gap-2 rounded-lg border border-line bg-canvas px-3.5 text-left text-sm text-muted transition-colors hover:border-primary/50 hover:bg-surface sm:max-w-md"
          aria-label="Search (Ctrl+K)"
        >
          <Icon name="search" className="h-4 w-4" />
          <span className="flex-1 truncate">Search tickets, assets, IP…</span>
          <kbd className="hidden rounded border border-line bg-surface px-1.5 py-0.5 font-sans text-[11px] sm:inline">Ctrl K</kbd>
        </button>
        <div className="ml-auto flex items-center gap-1 sm:gap-2">
          <NotificationBell />
          <ThemeSwitch />
        </div>
      </header>

      <main id="main" className="mx-auto max-w-7xl px-4 py-6 sm:px-6 lg:px-8 lg:py-8">
        <Outlet />
      </main>

      {paletteOpen && <CommandPalette onClose={() => setPaletteOpen(false)} />}
    </div>
  );
}
