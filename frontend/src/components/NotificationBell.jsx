import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { fetchInbox, markAllNotificationsRead, markNotificationRead } from '../api/inboxApi.js';
import { useApi } from '../hooks/useApi.js';
import { formatRelative, label } from '../utils/format.js';
import Icon from './Icon.jsx';
import { useInbox } from './InboxContext.jsx';
import { useToast } from './Toast.jsx';

/** Header bell with the unread count and a dropdown of the latest notifications. */
export default function NotificationBell() {
  const { unread } = useInbox();
  const [open, setOpen] = useState(false);
  const containerRef = useRef(null);
  const navigate = useNavigate();
  const toast = useToast();
  const recent = useApi((signal) => (open ? fetchInbox({ size: 6 }, signal) : Promise.resolve(null)), [open]);

  useEffect(() => {
    if (!open) {
      return undefined;
    }
    const onPointerDown = (event) => !containerRef.current?.contains(event.target) && setOpen(false);
    const onKeyDown = (event) => event.key === 'Escape' && setOpen(false);
    document.addEventListener('pointerdown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  async function openNotification(notification) {
    setOpen(false);
    if (!notification.read) {
      await markNotificationRead(notification.id).catch(() => {});
    }
    if (notification.ticketId) {
      navigate(`/tickets/${notification.ticketId}`);
    }
  }

  async function markAll() {
    try {
      await markAllNotificationsRead();
      recent.refresh();
      toast.success('All notifications marked as read.');
    } catch (error) {
      toast.error(error.message);
    }
  }

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={() => setOpen((value) => !value)}
        className="relative rounded-md p-2 text-muted transition-colors hover:bg-canvas hover:text-ink"
        aria-label={unread ? `Notifications, ${unread} unread` : 'Notifications'}
        aria-expanded={open}
        aria-haspopup="true"
        title="Notifications"
      >
        <Icon name="bell" className="h-5 w-5" />
        {unread > 0 && (
          <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-crimson-solid px-1 text-[11px] font-bold text-white ring-2 ring-surface" aria-hidden="true">
            {unread > 99 ? '99+' : unread}
          </span>
        )}
      </button>

      {open && (
        <div className="absolute right-0 z-40 mt-2 w-[min(22rem,calc(100vw-2rem))] overflow-hidden rounded-xl border border-line bg-surface shadow-2xl">
          <div className="flex items-center justify-between border-b border-line px-4 py-2.5">
            <h2 className="text-base font-semibold text-ink">Notifications</h2>
            {unread > 0 && (
              <button type="button" onClick={markAll} className="text-xs font-medium text-primary hover:underline">Mark all read</button>
            )}
          </div>
          {recent.loading && !recent.data && <p className="px-4 py-6 text-center text-sm text-muted">Loading…</p>}
          {recent.error && <p className="px-4 py-6 text-center text-sm text-crimson">{recent.error.message}</p>}
          {recent.data?.content.length === 0 && (
            <p className="px-4 py-8 text-center text-sm text-muted">You are all caught up.</p>
          )}
          {recent.data?.content.length > 0 && (
            <ul className="max-h-96 divide-y divide-line overflow-y-auto">
              {recent.data.content.map((notification) => (
                <li key={notification.id}>
                  <button
                    type="button"
                    onClick={() => openNotification(notification)}
                    className="flex w-full items-start gap-3 px-4 py-3 text-left transition-colors hover:bg-canvas"
                  >
                    <span
                      className={`mt-1.5 h-2 w-2 shrink-0 rounded-full ${notification.read ? 'bg-transparent' : 'bg-primary-solid'}`}
                      aria-hidden="true"
                    />
                    <span className="min-w-0 flex-1">
                      <span className={`block text-sm ${notification.read ? 'text-muted' : 'font-medium text-ink'}`}>
                        {!notification.read && <span className="sr-only">Unread: </span>}
                        {notification.title}
                      </span>
                      <span className="mt-0.5 block text-xs text-muted">{label(notification.type)} · {formatRelative(notification.createdAt)}</span>
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}
          <Link to="/inbox" onClick={() => setOpen(false)} className="block border-t border-line px-4 py-2.5 text-center text-sm font-medium text-primary hover:bg-canvas">
            View all notifications
          </Link>
        </div>
      )}
    </div>
  );
}
