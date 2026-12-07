import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router';
import { changeTicketStatus, fetchTickets } from '../api/ticketsApi.js';
import { useApi } from '../hooks/useApi.js';
import { formatDateTime, formatRelative, label, STATUS_TRANSITIONS } from '../utils/format.js';
import { PriorityBadge, TicketStatusBadge } from './Badge.jsx';
import { Avatar } from './Layout.jsx';
import { ConfirmDialog } from './Modal.jsx';
import { ErrorState, LoadingState } from './States.jsx';
import { useToast } from './Toast.jsx';

const PAGE_SIZE = 25;

/**
 * Tickets grouped by status. Staff can drag a card to another column (or use its "Move to"
 * menu, which also works with the keyboard and on touch screens). Every move must be confirmed;
 * the card returns to its column when the move is cancelled or fails.
 *
 * @param params  the list filters (search, priority, ...) without status and paging
 * @param statuses the columns to show
 */
export default function KanbanBoard({ params, statuses, canMove }) {
  const toast = useToast();
  // Pages loaded per column (25 tickets each); "Load more" adds a page.
  const [pages, setPages] = useState({});
  const pagesKey = statuses.map((status) => pages[status] ?? 1).join();
  const board = useApi(
    (signal) => Promise.all(statuses.map(async (status) => {
      const count = pages[status] ?? 1;
      const results = await Promise.all(Array.from({ length: count }, (_, page) => fetchTickets(
        { ...params, status, page, size: PAGE_SIZE, sort: 'updatedAt,desc' }, signal)));
      return { content: results.flatMap((result) => result.content), totalElements: results[0].totalElements };
    })),
    [JSON.stringify(params), statuses.join(), pagesKey],
    { refreshInterval: 30_000 },
  );
  const [dragging, setDragging] = useState(null); // { ticket, from }
  const [dropTarget, setDropTarget] = useState(null);
  const [pending, setPending] = useState(null); // move waiting for confirmation: { ticket, from, to }
  const [moved, setMoved] = useState({}); // ticketId -> status, until the next refresh arrives

  // Fresh data from the server replaces the local adjustments.
  useEffect(() => setMoved({}), [board.data]);

  const columns = useMemo(() => {
    if (!board.data) {
      return null;
    }
    const overrides = { ...moved, ...(pending ? { [pending.ticket.id]: pending.to } : {}) };
    const all = board.data.flatMap((page, index) => page.content.map((ticket) => ({ ...ticket, status: statuses[index] })));
    return statuses.map((status, index) => {
      const tickets = all.filter((ticket) => (overrides[ticket.id] ?? ticket.status) === status)
        .map((ticket) => ({ ...ticket, status }));
      const delta = tickets.length - board.data[index].content.length;
      return { status, tickets, total: board.data[index].totalElements + delta, more: board.data[index].totalElements - board.data[index].content.length };
    });
  }, [board.data, moved, pending, statuses]);

  const allowed = (from, to) => from !== to && STATUS_TRANSITIONS[from]?.includes(to);

  function requestMove(ticket, to) {
    if (canMove && allowed(ticket.status, to)) {
      setPending({ ticket, from: ticket.status, to });
    }
  }

  async function confirmMove() {
    const move = pending;
    try {
      await changeTicketStatus(move.ticket.id, move.to);
      setMoved((current) => ({ ...current, [move.ticket.id]: move.to }));
      toast.success(`Ticket #${move.ticket.id} moved to ${label(move.to)}.`);
    } catch (error) {
      toast.error(`Ticket #${move.ticket.id} was not moved: ${error.message}`);
    } finally {
      setPending(null);
    }
  }

  if (board.error) {
    return <ErrorState error={board.error} onRetry={board.reload} />;
  }
  if (!columns) {
    return <LoadingState label="Loading board…" />;
  }

  return (
    <>
      <div className="flex snap-x gap-3 overflow-x-auto p-3" aria-label="Ticket board">
        {columns.map((column) => {
          const canDrop = dragging && allowed(dragging.from, column.status);
          return (
            <section
              key={column.status}
              aria-label={`${label(column.status)}, ${column.total} tickets`}
              className={`flex w-80 shrink-0 snap-start flex-col rounded-xl border bg-canvas transition-colors
                ${dropTarget === column.status && canDrop ? 'border-primary bg-primary-soft' : 'border-line'}
                ${dragging && !canDrop && dragging.from !== column.status ? 'opacity-50' : ''}`}
              onDragOver={(event) => {
                if (canDrop) {
                  event.preventDefault();
                  setDropTarget(column.status);
                }
              }}
              onDragLeave={() => setDropTarget((current) => (current === column.status ? null : current))}
              onDrop={(event) => {
                event.preventDefault();
                setDropTarget(null);
                if (dragging) {
                  requestMove(dragging.ticket, column.status);
                }
                setDragging(null);
              }}
            >
              <header className="flex items-center justify-between px-3 py-2.5">
                <TicketStatusBadge status={column.status} />
                <span className="rounded-full bg-surface px-2 py-0.5 text-xs font-bold tabular-nums text-ink ring-1 ring-line">{column.total}</span>
              </header>
              <ol className="flex min-h-24 flex-1 flex-col gap-2 px-2 pb-2">
                {column.tickets.length === 0 && (
                  <li className="rounded-md border border-dashed border-line px-3 py-6 text-center text-xs text-muted">
                    {canDrop ? 'Drop here' : 'No tickets'}
                  </li>
                )}
                {column.tickets.map((ticket) => (
                  <TicketCard
                    key={ticket.id}
                    ticket={ticket}
                    draggable={canMove && STATUS_TRANSITIONS[ticket.status]?.length > 0 && !pending}
                    onDragStart={() => setDragging({ ticket, from: ticket.status })}
                    onDragEnd={() => { setDragging(null); setDropTarget(null); }}
                    moveOptions={canMove ? STATUS_TRANSITIONS[ticket.status] ?? [] : []}
                    onMove={(to) => requestMove(ticket, to)}
                    pending={pending?.ticket.id === ticket.id}
                  />
                ))}
              </ol>
              {column.more > 0 && (
                <button
                  type="button"
                  onClick={() => setPages((current) => ({ ...current, [column.status]: (current[column.status] ?? 1) + 1 }))}
                  disabled={board.loading}
                  className="mx-2 mb-2 rounded-lg border border-dashed border-line bg-surface px-3 py-2 text-sm font-semibold text-primary transition-colors hover:border-primary/50 hover:bg-primary-soft/50 disabled:opacity-60"
                >
                  {board.loading ? 'Loading…' : `Load ${Math.min(column.more, PAGE_SIZE)} more (${column.more} not shown)`}
                </button>
              )}
            </section>
          );
        })}
      </div>

      {pending && (
        <ConfirmDialog
          tone="primary"
          title="Change ticket status?"
          confirmLabel={`Move to ${label(pending.to)}`}
          message={(
            <div className="space-y-3 text-sm">
              <p className="text-muted">This saves the new status, adds it to the ticket history and notifies the people involved.</p>
              <div className="rounded-md border border-line bg-canvas px-3 py-2">
                <p className="font-medium text-ink">#{pending.ticket.id} {pending.ticket.title}</p>
                <p className="mt-1 flex flex-wrap items-center gap-2 text-xs text-muted">
                  <TicketStatusBadge status={pending.from} /> → <TicketStatusBadge status={pending.to} />
                </p>
              </div>
            </div>
          )}
          onConfirm={confirmMove}
          onClose={() => setPending(null)}
        />
      )}
    </>
  );
}

function TicketCard({ ticket, draggable, onDragStart, onDragEnd, moveOptions, onMove, pending }) {
  const critical = ticket.priority === 'CRITICAL';
  return (
    <li
      draggable={draggable}
      onDragStart={(event) => {
        event.dataTransfer.effectAllowed = 'move';
        event.dataTransfer.setData('text/plain', String(ticket.id));
        onDragStart();
      }}
      onDragEnd={onDragEnd}
      className={`rounded-lg border bg-surface p-3.5 shadow-sm transition-all duration-150 hover:-translate-y-0.5 hover:border-primary/40 hover:shadow-md
        ${critical ? 'border-l-4 border-crimson/60 border-l-crimson' : 'border-line'}
        ${draggable ? 'cursor-grab active:cursor-grabbing' : ''} ${pending ? 'ring-2 ring-primary/40' : ''}`}
    >
      <div className="flex items-start justify-between gap-2">
        <span className="font-mono text-xs font-semibold text-muted">#{ticket.id}</span>
        <PriorityBadge priority={ticket.priority} />
      </div>
      <Link to={`/tickets/${ticket.id}`} className="mt-1.5 block text-[15px] font-semibold leading-snug text-ink hover:text-primary" draggable={false}>
        {ticket.title}
      </Link>
      <div className="mt-2.5 flex items-center justify-between gap-2 text-xs text-muted">
        <span className="flex min-w-0 items-center gap-1.5">
          {ticket.assignee ? <Avatar name={ticket.assignee.fullName} size="h-5 w-5 text-[9px]" /> : null}
          <span className="truncate">{ticket.assignee?.fullName ?? 'Unassigned'}</span>
        </span>
        <time dateTime={ticket.updatedAt} title={`Created ${formatDateTime(ticket.createdAt)} · updated ${formatDateTime(ticket.updatedAt)}`}>
          {formatRelative(ticket.updatedAt)}
        </time>
      </div>
      {moveOptions.length > 0 && (
        <label className="mt-2.5 block">
          <span className="sr-only">Move ticket #{ticket.id} to</span>
          <select
            value=""
            onChange={(event) => event.target.value && onMove(event.target.value)}
            className="h-7 w-full rounded border border-line bg-surface px-2 text-xs text-muted focus:border-primary focus:outline-none"
          >
            <option value="">Move to…</option>
            {moveOptions.map((status) => <option key={status} value={status}>{label(status)}</option>)}
          </select>
        </label>
      )}
    </li>
  );
}
