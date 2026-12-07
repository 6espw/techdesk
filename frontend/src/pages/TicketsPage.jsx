import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { fetchCategories } from '../api/categoriesApi.js';
import { fetchTickets } from '../api/ticketsApi.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { PriorityBadge, TicketStatusBadge } from '../components/Badge.jsx';
import { ButtonLink } from '../components/Button.jsx';
import KanbanBoard from '../components/KanbanBoard.jsx';
import { Input, Select } from '../components/Form.jsx';
import Icon from '../components/Icon.jsx';
import { PageHeader, Pagination, tableClasses as t } from '../components/Layout.jsx';
import { EmptyState, ErrorState, LoadingState } from '../components/States.jsx';
import { useApi } from '../hooks/useApi.js';
import { formatDate, formatDateTime, isStaff, label, TICKET_PRIORITIES, TICKET_STATUSES } from '../utils/format.js';

const PAGE_SIZE = 20;

/** Turns the "assignment" filter (any / unassigned / mine / a user id) into API parameters. */
function assignmentParams(assignment, userId) {
  if (assignment === 'unassigned') {
    return { unassigned: true };
  }
  if (assignment === 'mine') {
    return { assigneeId: userId };
  }
  return assignment ? { assigneeId: assignment } : {};
}

export default function TicketsPage() {
  const { user } = useAuth();
  const staff = isStaff(user);
  // Filters live in the URL, so they survive a reload and work with the back button.
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = Object.fromEntries(searchParams);
  const page = Number(filters.page ?? 0);
  const [searchText, setSearchText] = useState(filters.search ?? '');

  const categories = useApi(fetchCategories, []);
  const kanban = filters.view === 'kanban';
  // Filters shared by the list and the board (the board shows the statuses as columns).
  const sharedParams = {
    priority: filters.priority,
    categoryId: filters.categoryId,
    search: filters.search,
    unresolved: filters.open === 'true' ? true : undefined,
    resolved: filters.resolved === 'true' ? true : undefined,
    resolvedSince: filters.resolvedSince,
    ...assignmentParams(filters.assignment, user.id),
  };
  const tickets = useApi((signal) => (kanban ? Promise.resolve(null) : fetchTickets({
    ...sharedParams,
    status: filters.status,
    page,
    size: PAGE_SIZE,
    sort: 'createdAt,desc',
  }, signal)), [searchParams.toString()], { refreshInterval: kanban ? 0 : 30_000 });
  const boardStatuses = TICKET_STATUSES.filter((status) => (filters.status ? status === filters.status
    : filters.open !== 'true' || !['RESOLVED', 'CLOSED'].includes(status)));

  function setFilter(name, value) {
    const next = new URLSearchParams(searchParams);
    if (value) {
      next.set(name, value);
    } else {
      next.delete(name);
    }
    if (name !== 'page') {
      next.delete('page');
    }
    setSearchParams(next);
  }

  const hasFilters = ['status', 'open', 'resolved', 'resolvedSince', 'priority', 'categoryId', 'assignment', 'search']
    .some((name) => filters[name]);

  /** The status menu also offers "unresolved" (open, in progress and on hold together). */
  function setStatusFilter(value) {
    const next = new URLSearchParams(searchParams);
    next.delete('status');
    next.delete('open');
    next.delete('page');
    if (value === 'UNRESOLVED') {
      next.set('open', 'true');
    } else if (value) {
      next.set('status', value);
    }
    setSearchParams(next);
  }

  const viewButton = (value, icon, text) => (
    <button
      type="button"
      role="radio"
      aria-checked={(value === 'kanban') === kanban}
      onClick={() => setFilter('view', value === 'kanban' ? 'kanban' : '')}
      className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-sm font-semibold transition-colors ${(value === 'kanban') === kanban
        ? 'bg-primary-soft text-primary' : 'text-muted hover:bg-canvas hover:text-ink'}`}
    >
      <Icon name={icon} className="h-4 w-4" />{text}
    </button>
  );

  return (
    <>
      <PageHeader
        title={staff ? 'Tickets' : 'My tickets'}
        description={staff ? 'All incidents and service requests.' : 'Problems and requests you have reported.'}
        actions={(
          <>
            <div role="radiogroup" aria-label="View" className="flex rounded-md border border-line bg-surface p-0.5">
              {viewButton('list', 'list', 'List')}
              {viewButton('kanban', 'board', 'Board')}
            </div>
            <ButtonLink to="/tickets/new" icon="plus">New ticket</ButtonLink>
          </>
        )}
      />

      <section className="rounded-xl border border-line bg-surface shadow-sm">
        <div className="flex flex-wrap items-center gap-2 border-b border-line p-3">
          <form
            className="relative min-w-[200px] flex-1"
            onSubmit={(event) => { event.preventDefault(); setFilter('search', searchText.trim()); }}
            role="search"
          >
            <Icon name="search" className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-muted" />
            <Input
              type="search"
              placeholder="Search title or description, press Enter"
              aria-label="Search tickets"
              className="pl-9"
              value={searchText}
              onChange={(event) => setSearchText(event.target.value)}
            />
          </form>
          <Select aria-label="Status" className="w-auto" value={filters.open === 'true' ? 'UNRESOLVED' : filters.status ?? ''} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">All statuses</option>
            <option value="UNRESOLVED">Unresolved</option>
            {TICKET_STATUSES.map((status) => <option key={status} value={status}>{label(status)}</option>)}
          </Select>
          <Select aria-label="Priority" className="w-auto" value={filters.priority ?? ''} onChange={(e) => setFilter('priority', e.target.value)}>
            <option value="">All priorities</option>
            {TICKET_PRIORITIES.map((priority) => <option key={priority} value={priority}>{label(priority)}</option>)}
          </Select>
          <Select aria-label="Category" className="w-auto" value={filters.categoryId ?? ''} onChange={(e) => setFilter('categoryId', e.target.value)}>
            <option value="">All categories</option>
            {categories.data?.map((category) => <option key={category.id} value={category.id}>{category.name}</option>)}
          </Select>
          {staff && (
            <Select aria-label="Assignment" className="w-auto" value={filters.assignment ?? ''} onChange={(e) => setFilter('assignment', e.target.value)}>
              <option value="">Any assignee</option>
              <option value="mine">Assigned to me</option>
              <option value="unassigned">Unassigned</option>
              {filters.assignment && !['mine', 'unassigned'].includes(filters.assignment) && (
                <option value={filters.assignment}>Selected technician</option>
              )}
            </Select>
          )}
          {(filters.resolvedSince || filters.resolved) && (
            <button
              type="button"
              onClick={() => { const next = new URLSearchParams(searchParams); next.delete('resolved'); next.delete('resolvedSince'); next.delete('page'); setSearchParams(next); }}
              className="inline-flex h-10 items-center gap-1.5 rounded-lg bg-success-soft px-3 text-sm font-semibold text-success ring-1 ring-success/30 hover:ring-success/60"
              aria-label="Remove the resolved filter"
            >
              {filters.resolvedSince ? `Resolved since ${formatDate(filters.resolvedSince)}` : 'Resolved (any time)'}
              <Icon name="close" className="h-3.5 w-3.5" />
            </button>
          )}
          {hasFilters && (
            <button
              type="button"
              className="px-2 text-sm font-medium text-primary hover:underline"
              onClick={() => { setSearchText(''); setSearchParams(kanban ? { view: 'kanban' } : {}); }}
            >
              Clear filters
            </button>
          )}
        </div>

        {kanban && <KanbanBoard params={sharedParams} statuses={boardStatuses} canMove={staff} />}
        {tickets.error && <ErrorState error={tickets.error} onRetry={tickets.reload} />}
        {!kanban && !tickets.error && tickets.loading && !tickets.data && <LoadingState label="Loading tickets…" />}
        {tickets.data && tickets.data.content.length === 0 && (
          <EmptyState
            icon="ticket"
            title={hasFilters ? 'No matching tickets' : 'No tickets yet'}
            message={hasFilters ? 'Try different filters.' : 'Report a problem to create the first ticket.'}
          />
        )}
        {tickets.data && tickets.data.content.length > 0 && (
          <>
            {/* Small screens: one card per ticket instead of a wide table. */}
            <ul className={`divide-y divide-line sm:hidden ${tickets.loading ? 'opacity-60' : ''}`}>
              {tickets.data.content.map((ticket) => (
                <li key={ticket.id} className={ticket.priority === 'CRITICAL' && !['RESOLVED', 'CLOSED'].includes(ticket.status) ? 'bg-crimson-soft/50' : ''}>
                  <Link to={`/tickets/${ticket.id}`} className="block px-4 py-3.5 transition-colors active:bg-primary-soft/50">
                    <span className="flex items-start justify-between gap-3">
                      <span className="min-w-0">
                        <span className="block font-mono text-xs font-semibold text-muted">#{ticket.id}</span>
                        <span className="mt-0.5 block font-semibold leading-snug text-ink">{ticket.title}</span>
                      </span>
                      <PriorityBadge priority={ticket.priority} />
                    </span>
                    <span className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1.5 text-sm text-muted">
                      <TicketStatusBadge status={ticket.status} />
                      <span>{ticket.assignee?.fullName ?? 'Unassigned'}</span>
                      <span>{formatDateTime(ticket.createdAt)}</span>
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
            <div className={`${t.wrapper} hidden sm:block ${tickets.loading ? 'opacity-60' : ''}`}>
              <table className={t.table}>
                <thead className={t.head}>
                  <tr>
                    <th className={`${t.th} w-16`}>#</th>
                    <th className={t.th}>Title</th>
                    <th className={t.th}>Status</th>
                    <th className={t.th}>Priority</th>
                    {staff && <th className={t.th}>Requester</th>}
                    <th className={t.th}>Assignee</th>
                    <th className={t.th}>Created</th>
                  </tr>
                </thead>
                <tbody>
                  {tickets.data.content.map((ticket) => (
                    <tr key={ticket.id} className={`${t.row} ${ticket.priority === 'CRITICAL' && ticket.status !== 'CLOSED' && ticket.status !== 'RESOLVED' ? 'bg-crimson-soft/50' : ''}`}>
                      <td className={`${t.td} font-mono text-xs text-muted`}>{ticket.id}</td>
                      <td className={t.td}>
                        <Link to={`/tickets/${ticket.id}`} className="font-medium text-ink hover:text-primary">{ticket.title}</Link>
                        <p className="text-xs text-muted">{ticket.category.name}{ticket.asset && ` · ${ticket.asset.assetTag}`}</p>
                      </td>
                      <td className={t.td}><TicketStatusBadge status={ticket.status} /></td>
                      <td className={t.td}><PriorityBadge priority={ticket.priority} /></td>
                      {staff && <td className={t.td}>{ticket.requester.fullName}</td>}
                      <td className={t.td}>{ticket.assignee?.fullName ?? <span className="text-muted">Unassigned</span>}</td>
                      <td className={`${t.td} whitespace-nowrap text-muted`}>{formatDateTime(ticket.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination {...tickets.data} size={PAGE_SIZE} onChange={(next) => setFilter('page', String(next))} />
          </>
        )}
      </section>
    </>
  );
}
