import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { fetchAssets } from '../api/assetsApi.js';
import { fetchCategories } from '../api/categoriesApi.js';
import {
  addComment, assignTicket, changeTicketStatus, deleteTicket, fetchActivities, fetchComments, fetchTicket, updateTicket,
} from '../api/ticketsApi.js';
import { fetchAssignableUsers } from '../api/usersApi.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { Badge, PriorityBadge, TicketStatusBadge } from '../components/Badge.jsx';
import Button, { ButtonLink } from '../components/Button.jsx';
import { Checkbox, Field, Input, Select, Textarea, useForm } from '../components/Form.jsx';
import { Avatar, DetailItem, PageHeader, Panel } from '../components/Layout.jsx';
import Icon from '../components/Icon.jsx';
import { ConfirmDialog, Modal, UnsavedChangesDialog } from '../components/Modal.jsx';
import { Alert, EmptyState, ErrorState, LoadingState } from '../components/States.jsx';
import { useToast } from '../components/Toast.jsx';
import { useApi } from '../hooks/useApi.js';
import { useUnsavedChanges } from '../hooks/useUnsavedChanges.js';
import {
  applyPendingChanges, getPendingChanges, hasPendingChanges, initialDraft, singleFlight,
} from '../utils/ticketWorkflow.js';
import { formatDateTime, formatRelative, isStaff, label, STATUS_TRANSITIONS, TICKET_PRIORITIES, toId } from '../utils/format.js';

export default function TicketDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const staff = isStaff(user);
  const ticket = useApi((signal) => fetchTicket(id, signal), [id]);
  const comments = useApi((signal) => fetchComments(id, signal), [id]);
  const activities = useApi((signal) => fetchActivities(id, signal), [id]);
  const [editing, setEditing] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const toast = useToast();
  // Pending workflow selections and an unsent comment count as unsaved changes.
  const [dirtyParts, setDirtyParts] = useState({});
  const { blocker, allowNavigation } = useUnsavedChanges(Object.values(dirtyParts).some(Boolean));
  const markDirty = (part) => (dirty) => setDirtyParts((parts) => (parts[part] === dirty ? parts : { ...parts, [part]: dirty }));

  if (ticket.loading && !ticket.data) {
    return <LoadingState label="Loading ticket…" />;
  }
  if (ticket.error?.status === 404) {
    return (
      <EmptyState
        icon="ticket"
        title="Ticket not found"
        message="It does not exist or you do not have access to it."
        action={<ButtonLink to="/tickets" variant="secondary">Back to tickets</ButtonLink>}
      />
    );
  }
  if (ticket.error) {
    return <ErrorState error={ticket.error} onRetry={ticket.reload} />;
  }

  const current = ticket.data;
  const closed = current.status === 'CLOSED';
  const refreshTicket = () => {
    ticket.reload();
    activities.reload();
  };

  return (
    <>
      <PageHeader
        back={{ to: '/tickets', label: 'Tickets' }}
        title={current.title}
        description={`#${current.id} · reported by ${current.requester.fullName} · ${formatDateTime(current.createdAt)}`}
        actions={staff && (
          <>
            {!closed && <Button variant="secondary" icon="edit" onClick={() => setEditing(true)}>Edit</Button>}
            {user.role === 'ADMIN' && <Button variant="secondary" icon="trash" onClick={() => setDeleting(true)}>Delete</Button>}
          </>
        )}
      />

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          <Panel title="Description">
            <p className="whitespace-pre-line text-sm leading-relaxed text-ink">{current.description}</p>
          </Panel>
          <CommentsPanel
            ticketId={current.id}
            closed={closed}
            staff={staff}
            comments={comments}
            onAdded={() => { comments.reload(); activities.reload(); }}
            onDirtyChange={markDirty('comment')}
          />
        </div>

        <div className="space-y-6">
          <Panel title="Details">
            <dl className="-my-2 divide-y divide-line">
              <DetailItem label="Status"><TicketStatusBadge status={current.status} /></DetailItem>
              <DetailItem label="Priority"><PriorityBadge priority={current.priority} /></DetailItem>
              <DetailItem label="Category">{current.category.name}</DetailItem>
              <DetailItem label="Requester">{current.requester.fullName}</DetailItem>
              <DetailItem label="Assignee">{current.assignee?.fullName ?? <span className="text-muted">Unassigned</span>}</DetailItem>
              <DetailItem label="Device">
                {current.asset
                  ? <Link to={`/assets/${current.asset.id}`} className="font-mono text-xs text-primary hover:underline">{current.asset.assetTag}</Link>
                  : <span className="text-muted">None</span>}
              </DetailItem>
              <DetailItem label="Last update">{formatDateTime(current.updatedAt)}</DetailItem>
              {current.resolvedAt && <DetailItem label="Resolved">{formatDateTime(current.resolvedAt)}</DetailItem>}
              {current.closedAt && <DetailItem label="Closed">{formatDateTime(current.closedAt)}</DetailItem>}
            </dl>
          </Panel>
          {staff && <TicketActions ticket={current} currentUserId={user.id} onChanged={refreshTicket} onDirtyChange={markDirty('workflow')} />}
          <Timeline activities={activities} comments={comments} />
        </div>
      </div>

      {editing && (
        <TicketEditModal ticket={current} onClose={() => setEditing(false)} onSaved={() => { setEditing(false); refreshTicket(); toast.success('Ticket saved.'); }} />
      )}
      {deleting && (
        <ConfirmDialog
          title="Delete ticket"
          message={`Ticket #${current.id} and all its comments and history will be deleted permanently.`}
          confirmLabel="Delete ticket"
          onClose={() => setDeleting(false)}
          onConfirm={async () => {
            await deleteTicket(current.id);
            allowNavigation();
            toast.success(`Ticket #${current.id} was deleted.`);
            navigate('/tickets', { replace: true });
          }}
        />
      )}
      <UnsavedChangesDialog blocker={blocker} />
    </>
  );
}

/**
 * Status workflow and assignment (staff only). Selections are kept in a local draft; nothing is
 * saved (no history entry, no e-mail) until Apply is clicked.
 */
function TicketActions({ ticket, currentUserId, onChanged, onDirtyChange }) {
  const toast = useToast();
  const assignable = useApi(fetchAssignableUsers, []);
  const [draft, setDraft] = useState(() => initialDraft(ticket));
  const [draftVersion, setDraftVersion] = useState(ticket.version);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  // Ignores further clicks while a submission is running (state updates are not immediate).
  const applyOnce = useRef(singleFlight((action) => action())).current;
  const transitions = STATUS_TRANSITIONS[ticket.status];
  const closed = ticket.status === 'CLOSED';
  const changes = getPendingChanges(ticket, draft);
  const pendingChanges = hasPendingChanges(changes);

  useEffect(() => onDirtyChange(pendingChanges), [pendingChanges, onDirtyChange]);

  // After a save the ticket has a new version: start again from the saved values.
  if (ticket.version !== draftVersion) {
    setDraftVersion(ticket.version);
    setDraft(initialDraft(ticket));
  }

  const setField = (name) => (event) => setDraft((values) => ({ ...values, [name]: event.target.value }));

  function handleApply() {
    return applyOnce(async () => {
      setBusy(true);
      setError(null);
      try {
        await applyPendingChanges(ticket.id, changes, { assignTicket, changeTicketStatus });
        toast.success(`Ticket #${ticket.id} updated.`);
      } catch (caught) {
        setError(caught);
      } finally {
        setBusy(false);
        onChanged();
      }
    });
  }

  return (
    <Panel title="Workflow">
      <div className="space-y-4">
        <Field label="Change status" htmlFor="nextStatus">
          <Select id="nextStatus" value={draft.status} onChange={setField('status')} disabled={busy || closed}>
            <option value="">{closed ? 'Closed tickets are final' : 'Select new status…'}</option>
            {transitions.map((status) => <option key={status} value={status}>{label(status)}</option>)}
          </Select>
        </Field>

        <Field label="Assignee" htmlFor="assignee">
          <Select id="assignee" value={draft.assigneeId} onChange={setField('assigneeId')} disabled={busy || closed || assignable.loading}>
            <option value="">Unassigned</option>
            {assignable.data?.map((person) => <option key={person.id} value={person.id}>{person.fullName}</option>)}
          </Select>
        </Field>
        {error && <Alert>{error.message}</Alert>}
        {!closed && (
          <div className="flex flex-wrap items-center justify-between gap-2">
            {draft.assigneeId !== String(currentUserId) ? (
              <Button
                variant="secondary"
                size="sm"
                icon="user"
                disabled={busy}
                onClick={() => setDraft((values) => ({ ...values, assigneeId: String(currentUserId) }))}
              >
                Assign to me
              </Button>
            ) : <span />}
            <Button disabled={busy || !pendingChanges} onClick={handleApply} title={pendingChanges ? 'Save the selected changes' : 'Select a new status or assignee first'}>
              {busy ? 'Applying…' : 'Apply'}
            </Button>
          </div>
        )}
      </div>
    </Panel>
  );
}

function CommentsPanel({ ticketId, closed, staff, comments, onAdded, onDirtyChange }) {
  const form = useForm({ body: '', internal: false });
  const toast = useToast();
  const hasText = form.values.body.trim() !== '';

  useEffect(() => onDirtyChange(hasText), [hasText, onDirtyChange]);

  async function handleSubmit(event) {
    event.preventDefault();
    const saved = await form.submit(() => addComment(ticketId, { body: form.values.body, internal: form.values.internal }));
    if (saved) {
      toast.success(form.values.internal ? 'Internal note added.' : 'Comment added.');
      form.setValues({ body: '', internal: false });
      onAdded();
    }
  }

  return (
    <Panel title="Conversation" padded={false}>
      {comments.error && <ErrorState error={comments.error} onRetry={comments.reload} />}
      {comments.loading && !comments.data && <LoadingState label="Loading comments…" />}
      {comments.data?.length === 0 && <p className="px-4 py-6 text-center text-sm text-muted">No comments yet.</p>}
      {comments.data?.length > 0 && (
        <ol className="divide-y divide-line">
          {comments.data.map((comment) => (
            <li key={comment.id} className={`flex gap-3 px-4 py-3.5 ${comment.internal ? 'bg-violet-soft/60' : ''}`}>
              <Avatar name={comment.author.fullName} />
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-xs">
                  <span className="font-semibold text-ink">{comment.author.fullName}</span>
                  <span className="text-muted">{formatDateTime(comment.createdAt)}</span>
                  {comment.internal && <Badge tone="violet"><Icon name="lock" className="h-3 w-3" />Internal note · staff only</Badge>}
                </div>
                <p className="mt-1 whitespace-pre-line text-sm text-ink">{comment.body}</p>
              </div>
            </li>
          ))}
        </ol>
      )}

      <div className="border-t border-line p-4">
        {closed ? (
          <p className="text-sm text-muted">This ticket is closed. New comments are not possible.</p>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-3" noValidate>
            <label htmlFor="body" className="sr-only">Add a comment</label>
            <Textarea rows={3} placeholder="Write a comment…" {...form.bind('body')} />
            {form.error && <Alert>{form.fieldError('body') ?? form.error.message}</Alert>}
            <div className="flex flex-wrap items-center justify-between gap-3">
              {staff ? (
                <Checkbox
                  label="Internal note (visible to staff only)"
                  checked={form.values.internal}
                  onChange={(e) => form.setValues((values) => ({ ...values, internal: e.target.checked }))}
                />
              ) : <span />}
              <Button type="submit" disabled={form.busy || !form.values.body.trim()}>
                {form.busy ? 'Posting…' : form.values.internal ? 'Add internal note' : 'Add comment'}
              </Button>
            </div>
          </form>
        )}
      </div>
    </Panel>
  );
}

function describeActivity(activity) {
  const { activityType: type, oldValue, newValue } = activity;
  switch (type) {
    case 'CREATED': return 'created the ticket';
    case 'STATUS_CHANGED': return `changed status from ${label(oldValue)} to ${label(newValue)}`;
    case 'PRIORITY_CHANGED': return `changed priority from ${label(oldValue)} to ${label(newValue)}`;
    case 'CATEGORY_CHANGED': return `moved it from ${oldValue} to ${newValue}`;
    case 'ASSIGNED': return `assigned it to ${newValue}`;
    case 'UNASSIGNED': return `removed ${oldValue} as assignee`;
    case 'ASSET_LINKED': return newValue ? `linked device ${newValue}` : `unlinked device ${oldValue}`;
    case 'COMMENT_ADDED': return 'added a comment';
    default: return label(type);
  }
}

const EVENT_STYLES = {
  CREATED: { icon: 'plus', kind: 'Created', dot: 'bg-primary-solid text-white' },
  STATUS: { icon: 'flag', kind: 'Status', dot: 'bg-violet-soft text-violet' },
  RESOLVED: { icon: 'check', kind: 'Resolved', dot: 'bg-success-soft text-success' },
  CLOSED: { icon: 'check', kind: 'Closed', dot: 'bg-slate-100 text-slate-700' },
  PRIORITY: { icon: 'alert', kind: 'Priority', dot: 'bg-orange-soft text-orange' },
  CRITICAL: { icon: 'alert', kind: 'Priority', dot: 'bg-crimson-solid text-white' },
  ASSIGNMENT: { icon: 'user', kind: 'Assignment', dot: 'bg-corporate-soft text-corporate' },
  DETAILS: { icon: 'edit', kind: 'Details', dot: 'bg-slate-100 text-slate-700' },
  COMMENT: { icon: 'comment', kind: 'Comment', dot: 'bg-corporate-soft text-corporate' },
  INTERNAL: { icon: 'lock', kind: 'Internal note · staff only', dot: 'bg-violet-soft text-primary' },
};

function activityStyle({ activityType: type, newValue }) {
  switch (type) {
    case 'CREATED': return EVENT_STYLES.CREATED;
    case 'STATUS_CHANGED': return EVENT_STYLES[newValue] ?? EVENT_STYLES.STATUS;
    case 'PRIORITY_CHANGED': return newValue === 'CRITICAL' ? EVENT_STYLES.CRITICAL : EVENT_STYLES.PRIORITY;
    case 'ASSIGNED':
    case 'UNASSIGNED': return EVENT_STYLES.ASSIGNMENT;
    default: return EVENT_STYLES.DETAILS;
  }
}

/**
 * Ticket timeline built only from stored records: the history entries plus the comments the
 * current user may read (the API never sends internal notes to regular users). Comments come
 * from the comments list, so the "added a comment" history entries are not shown twice.
 */
function Timeline({ activities, comments }) {
  const error = activities.error ?? comments.error;
  const events = activities.data && comments.data ? [
    ...activities.data
      .filter((activity) => activity.activityType !== 'COMMENT_ADDED')
      .map((activity) => ({
        key: `a${activity.id}`, at: activity.createdAt, actor: activity.actor.fullName,
        text: describeActivity(activity), style: activityStyle(activity),
      })),
    ...comments.data.map((comment) => ({
      key: `c${comment.id}`, at: comment.createdAt, actor: comment.author.fullName,
      text: comment.internal ? 'added an internal note' : 'commented',
      excerpt: comment.body, internal: comment.internal,
      style: comment.internal ? EVENT_STYLES.INTERNAL : EVENT_STYLES.COMMENT,
    })),
  ].sort((a, b) => new Date(a.at) - new Date(b.at)) : null;

  return (
    <Panel title="Timeline">
      {error && <ErrorState error={error} onRetry={() => { activities.reload(); comments.reload(); }} />}
      {!error && !events && <LoadingState label="Loading timeline…" rows={3} />}
      {events && (
        <ol className="relative space-y-4">
          <span className="absolute bottom-2 left-[15px] top-2 w-0.5 bg-line" aria-hidden="true" />
          {events.map((event) => (
            <li key={event.key} className="relative flex gap-3">
              <span className={`relative z-10 flex h-8 w-8 shrink-0 items-center justify-center rounded-full ring-4 ring-surface ${event.style.dot}`} aria-hidden="true">
                <Icon name={event.style.icon} className="h-3.5 w-3.5" />
              </span>
              <div className="min-w-0 flex-1 pt-0.5">
                <p className="text-xs font-semibold uppercase tracking-wide text-muted">{event.style.kind}</p>
                <p className="text-sm text-ink"><span className="font-medium">{event.actor}</span> {event.text}</p>
                {event.excerpt && (
                  <p className={`mt-1 line-clamp-2 rounded px-2 py-1 text-xs text-muted ${event.internal ? 'border border-dashed border-violet/50 bg-violet-soft/50' : 'bg-canvas'}`}>
                    {event.excerpt}
                  </p>
                )}
                <time dateTime={event.at} title={formatDateTime(event.at)} className="text-xs text-muted">{formatRelative(event.at)}</time>
              </div>
            </li>
          ))}
        </ol>
      )}
    </Panel>
  );
}

function TicketEditModal({ ticket, onClose, onSaved }) {
  const categories = useApi(fetchCategories, []);
  const assets = useApi((signal) => fetchAssets({ size: 100, sort: 'assetTag' }, signal), []);
  const form = useForm({
    title: ticket.title,
    description: ticket.description,
    priority: ticket.priority,
    categoryId: String(ticket.category.id),
    assetId: ticket.asset ? String(ticket.asset.id) : '',
  });

  async function handleSave() {
    const saved = await form.submit(() => updateTicket(ticket.id, {
      ...form.values,
      categoryId: toId(form.values.categoryId),
      assetId: toId(form.values.assetId),
    }));
    if (saved) {
      onSaved();
    }
  }

  return (
    <Modal
      title={`Edit ticket #${ticket.id}`}
      onClose={onClose}
      width="max-w-2xl"
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button onClick={handleSave} disabled={form.busy}>{form.busy ? 'Saving…' : 'Save changes'}</Button>
        </>
      )}
    >
      <div className="space-y-4">
        {form.error && !Object.keys(form.error.fieldErrors).length && <Alert>{form.error.message}</Alert>}
        <Field label="Title" htmlFor="title" error={form.fieldError('title')}><Input {...form.bind('title')} /></Field>
        <Field label="Description" htmlFor="description" error={form.fieldError('description')}>
          <Textarea rows={5} {...form.bind('description')} />
        </Field>
        <div className="grid gap-4 sm:grid-cols-3">
          <Field label="Priority" htmlFor="priority">
            <Select {...form.bind('priority')}>
              {TICKET_PRIORITIES.map((priority) => <option key={priority} value={priority}>{label(priority)}</option>)}
            </Select>
          </Field>
          <Field label="Category" htmlFor="categoryId">
            <Select {...form.bind('categoryId')}>
              {categories.data?.filter((c) => c.active || c.id === ticket.category.id).map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </Select>
          </Field>
          <Field label="Device" htmlFor="assetId">
            <Select {...form.bind('assetId')}>
              <option value="">None</option>
              {assets.data?.content.map((asset) => <option key={asset.id} value={asset.id}>{asset.assetTag} · {asset.name}</option>)}
            </Select>
          </Field>
        </div>
      </div>
    </Modal>
  );
}
