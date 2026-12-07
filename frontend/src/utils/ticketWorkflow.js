/**
 * Pending changes of the ticket workflow panel. Selections stay local until the user clicks
 * Apply; only then are API calls made (and history entries and notifications created).
 */

/** Local form values for a ticket: no status change, current assignee. */
export function initialDraft(ticket) {
  return { status: '', assigneeId: ticket.assignee ? String(ticket.assignee.id) : '' };
}

/** Compares the draft with the saved ticket; returns only what actually changes. */
export function getPendingChanges(ticket, draft) {
  const changes = {};
  const currentAssigneeId = ticket.assignee?.id ?? null;
  const assigneeId = draft.assigneeId === '' ? null : Number(draft.assigneeId);
  if (assigneeId !== currentAssigneeId) {
    changes.assigneeId = assigneeId;
  }
  if (draft.status && draft.status !== ticket.status) {
    changes.status = draft.status;
  }
  return changes;
}

export function hasPendingChanges(changes) {
  return Object.keys(changes).length > 0;
}

/**
 * Sends the changes. The assignment goes first, because a ticket that is being closed
 * cannot be reassigned afterwards.
 */
export async function applyPendingChanges(ticketId, changes, api) {
  if ('assigneeId' in changes) {
    await api.assignTicket(ticketId, changes.assigneeId);
  }
  if (changes.status) {
    await api.changeTicketStatus(ticketId, changes.status);
  }
}

/** Wraps an async function so that calls are ignored while a previous call is still running. */
export function singleFlight(fn) {
  let running = false;
  return async (...args) => {
    if (running) {
      return undefined;
    }
    running = true;
    try {
      return await fn(...args);
    } finally {
      running = false;
    }
  };
}
