import { useNavigate, useSearchParams } from 'react-router';
import { fetchInbox, markAllNotificationsRead, markNotificationRead } from '../api/inboxApi.js';
import Button from '../components/Button.jsx';
import Icon from '../components/Icon.jsx';
import { useInbox } from '../components/InboxContext.jsx';
import { PageHeader, Pagination } from '../components/Layout.jsx';
import { EmptyState, ErrorState, LoadingState } from '../components/States.jsx';
import { useToast } from '../components/Toast.jsx';
import { useApi } from '../hooks/useApi.js';
import { formatDateTime, formatRelative, label } from '../utils/format.js';

const PAGE_SIZE = 20;
const TYPE_ICONS = {
  TICKET_CREATED: 'ticket', TICKET_ASSIGNED: 'user', TICKET_STATUS_CHANGED: 'flag', TICKET_RESOLVED: 'check',
  TICKET_CLOSED: 'check', PUBLIC_COMMENT: 'comment', INTERNAL_NOTE: 'lock', CRITICAL_TICKET: 'alert',
};

/** Notification center: all in-app notifications of the current user, with a read/unread filter. */
export default function InboxPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const unreadOnly = searchParams.get('filter') === 'unread';
  const page = Number(searchParams.get('page') ?? 0);
  const navigate = useNavigate();
  const toast = useToast();
  const { unread } = useInbox();
  const inbox = useApi(
    (signal) => fetchInbox({ unread: unreadOnly, page, size: PAGE_SIZE }, signal),
    [unreadOnly, page],
    { refreshInterval: 30_000 },
  );

  function setFilter(filter) {
    setSearchParams(filter === 'unread' ? { filter } : {});
  }

  async function open(notification) {
    if (!notification.read) {
      await markNotificationRead(notification.id).catch(() => {});
    }
    if (notification.ticketId) {
      navigate(`/tickets/${notification.ticketId}`);
    }
  }

  async function markRead(notification) {
    try {
      await markNotificationRead(notification.id);
    } catch (error) {
      toast.error(error.message);
    }
  }

  async function markAll() {
    try {
      await markAllNotificationsRead();
      toast.success('All notifications marked as read.');
    } catch (error) {
      toast.error(error.message);
    }
  }

  const tabClass = (active) => `rounded-md px-3.5 py-1.5 text-sm font-semibold transition-colors ${active
    ? 'bg-primary-soft text-primary' : 'text-muted hover:bg-canvas hover:text-ink'}`;

  return (
    <>
      <PageHeader
        title="Notifications"
        description="Updates on tickets you requested, work on or administer."
        actions={<Button variant="secondary" icon="check" onClick={markAll} disabled={unread === 0}>Mark all as read</Button>}
      />
      <section className="rounded-xl border border-line bg-surface shadow-sm">
        <div className="flex items-center gap-1 border-b border-line p-2" role="tablist" aria-label="Filter notifications">
          <button type="button" role="tab" aria-selected={!unreadOnly} className={tabClass(!unreadOnly)} onClick={() => setFilter('all')}>All</button>
          <button type="button" role="tab" aria-selected={unreadOnly} className={tabClass(unreadOnly)} onClick={() => setFilter('unread')}>
            Unread{unread > 0 && <span className="ml-1.5 rounded-full bg-crimson-solid px-1.5 text-[11px] font-bold text-white">{unread}</span>}
          </button>
        </div>

        {inbox.error && <ErrorState error={inbox.error} onRetry={inbox.reload} />}
        {!inbox.error && inbox.loading && !inbox.data && <LoadingState label="Loading notifications…" />}
        {inbox.data?.content.length === 0 && (
          <EmptyState
            icon="bell"
            title={unreadOnly ? 'No unread notifications' : 'No notifications yet'}
            message={unreadOnly ? 'You are all caught up.' : 'You will be notified about changes to your tickets here.'}
          />
        )}
        {inbox.data?.content.length > 0 && (
          <>
            <ul className={`divide-y divide-line ${inbox.loading ? 'opacity-60' : ''}`}>
              {inbox.data.content.map((notification) => (
                <li key={notification.id} className={`flex items-start gap-3 px-4 py-3 transition-colors hover:bg-canvas/60 ${notification.read ? '' : 'border-l-4 border-l-primary-solid bg-primary-soft/50'}`}>
                  <span className={`mt-0.5 flex h-10 w-10 shrink-0 items-center justify-center rounded-full ${notification.type === 'CRITICAL_TICKET' ? 'bg-crimson-solid text-white' : 'bg-primary-soft text-primary'}`}>
                    <Icon name={TYPE_ICONS[notification.type] ?? 'bell'} className="h-4 w-4" />
                  </span>
                  <button type="button" onClick={() => open(notification)} className="min-w-0 flex-1 text-left">
                    <span className={`block text-base ${notification.read ? 'text-ink' : 'font-semibold text-ink'}`}>
                      {!notification.read && <span className="sr-only">Unread: </span>}
                      {notification.title}
                    </span>
                    <span className="mt-0.5 block text-xs text-muted">
                      {label(notification.type)} · <time dateTime={notification.createdAt} title={formatDateTime(notification.createdAt)}>{formatRelative(notification.createdAt)}</time>
                    </span>
                  </button>
                  {!notification.read && (
                    <Button size="sm" variant="ghost" onClick={() => markRead(notification)} title="Mark as read">Mark read</Button>
                  )}
                </li>
              ))}
            </ul>
            <Pagination {...inbox.data} size={PAGE_SIZE} onChange={(next) => setSearchParams({ ...(unreadOnly ? { filter: 'unread' } : {}), page: String(next) })} />
          </>
        )}
      </section>
    </>
  );
}
