import { useState } from 'react';
import { useSearchParams } from 'react-router';
import { createUser, deleteUser, fetchUsers, resetPassword, updateUser } from '../api/usersApi.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { Badge, RoleBadge } from '../components/Badge.jsx';
import Button from '../components/Button.jsx';
import { Checkbox, Field, Input, Select, useForm } from '../components/Form.jsx';
import Icon from '../components/Icon.jsx';
import { Avatar, PageHeader, Pagination, tableClasses as t } from '../components/Layout.jsx';
import { Modal } from '../components/Modal.jsx';
import { Alert, EmptyState, ErrorState, LoadingState } from '../components/States.jsx';
import { useApi } from '../hooks/useApi.js';
import { formatDateTime, label, ROLES } from '../utils/format.js';

const PAGE_SIZE = 20;

/** User administration (administrators only). */
export default function UsersPage() {
  const { user: currentUser } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = Object.fromEntries(searchParams);
  const page = Number(filters.page ?? 0);
  const [searchText, setSearchText] = useState(filters.search ?? '');
  // null = closed, {} = new user, a user object = edit that user
  const [editedUser, setEditedUser] = useState(null);
  const [passwordUser, setPasswordUser] = useState(null);
  const [deletedUser, setDeletedUser] = useState(null);
  const [notice, setNotice] = useState(null);

  const users = useApi((signal) => fetchUsers({
    search: filters.search,
    role: filters.role,
    active: filters.active,
    page,
    size: PAGE_SIZE,
    sort: 'fullName',
  }, signal), [searchParams.toString()]);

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

  return (
    <>
      <PageHeader
        title="Users"
        description="Accounts, roles and access."
        actions={<Button icon="plus" onClick={() => setEditedUser({})}>New user</Button>}
      />
      {notice && <div className="mb-4"><Alert tone="success">{notice}</Alert></div>}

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
              placeholder="Name or e-mail, press Enter"
              aria-label="Search users"
              className="pl-9"
              value={searchText}
              onChange={(event) => setSearchText(event.target.value)}
            />
          </form>
          <Select aria-label="Role" className="w-auto" value={filters.role ?? ''} onChange={(e) => setFilter('role', e.target.value)}>
            <option value="">All roles</option>
            {ROLES.map((role) => <option key={role} value={role}>{label(role)}</option>)}
          </Select>
          <Select aria-label="Account status" className="w-auto" value={filters.active ?? ''} onChange={(e) => setFilter('active', e.target.value)}>
            <option value="">Active and inactive</option>
            <option value="true">Active</option>
            <option value="false">Inactive</option>
          </Select>
        </div>

        {users.error && <ErrorState error={users.error} onRetry={users.reload} />}
        {!users.error && users.loading && !users.data && <LoadingState label="Loading users…" />}
        {users.data?.content.length === 0 && <EmptyState icon="users" title="No matching users" message="Try a different search or filter." />}
        {users.data?.content.length > 0 && (
          <>
            <div className={`${t.wrapper} ${users.loading ? 'opacity-60' : ''}`}>
              <table className={t.table}>
                <thead className={t.head}>
                  <tr>
                    <th className={t.th}>Name</th>
                    <th className={t.th}>Role</th>
                    <th className={t.th}>Department</th>
                    <th className={t.th}>Status</th>
                    <th className={t.th}>Created</th>
                    <th className={t.th}><span className="sr-only">Actions</span></th>
                  </tr>
                </thead>
                <tbody>
                  {users.data.content.map((person) => (
                    <tr key={person.id} className={t.row}>
                      <td className={t.td}>
                        <div className="flex items-center gap-3">
                          <Avatar name={person.fullName} />
                          <div className="min-w-0">
                            <p className="font-medium text-ink">{person.fullName}{person.id === currentUser.id && <span className="ml-1.5 text-xs font-normal text-muted">(you)</span>}</p>
                            <p className="text-xs text-muted">{person.email}</p>
                          </div>
                        </div>
                      </td>
                      <td className={t.td}><RoleBadge role={person.role} /></td>
                      <td className={t.td}>{person.department ?? <span className="text-muted">—</span>}</td>
                      <td className={t.td}>{person.active ? <Badge tone="green" dot>Active</Badge> : <Badge tone="red" dot>Inactive</Badge>}</td>
                      <td className={`${t.td} whitespace-nowrap text-muted`}>{formatDateTime(person.createdAt)}</td>
                      <td className={`${t.td} text-right`}>
                        <div className="flex justify-end gap-1">
                          <Button size="sm" variant="ghost" icon="edit" onClick={() => setEditedUser(person)}>Edit</Button>
                          <Button size="sm" variant="ghost" icon="key" onClick={() => setPasswordUser(person)}>Password</Button>
                          {person.id !== currentUser.id && (
                            <Button size="sm" variant="ghost" icon="trash" onClick={() => setDeletedUser(person)}>Delete</Button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination {...users.data} size={PAGE_SIZE} onChange={(next) => setFilter('page', String(next))} />
          </>
        )}
      </section>

      {editedUser && (
        <UserModal
          user={editedUser}
          onClose={() => setEditedUser(null)}
          onSaved={(saved) => {
            setEditedUser(null);
            setNotice(`${saved.fullName} was saved.`);
            users.reload();
          }}
        />
      )}
      {deletedUser && (
        <DeleteUserDialog
          user={deletedUser}
          onClose={() => setDeletedUser(null)}
          onDone={(message) => {
            setDeletedUser(null);
            setNotice(message);
            users.reload();
          }}
        />
      )}
      {passwordUser && (
        <PasswordModal
          user={passwordUser}
          onClose={() => setPasswordUser(null)}
          onSaved={() => {
            setNotice(`A new password was set for ${passwordUser.fullName}.`);
            setPasswordUser(null);
          }}
        />
      )}
    </>
  );
}

function UserModal({ user, onClose, onSaved }) {
  const isNew = !user.id;
  const form = useForm({
    email: user.email ?? '',
    fullName: user.fullName ?? '',
    role: user.role ?? 'USER',
    department: user.department ?? '',
    active: user.active ?? true,
    password: '',
  });

  async function handleSave() {
    const { email, fullName, role, department, active, password } = form.values;
    const saved = await form.submit(() => (isNew
      ? createUser({ email, fullName, role, department: department || null, password })
      : updateUser(user.id, { fullName, role, department: department || null, active })));
    if (saved) {
      onSaved(saved);
    }
  }

  return (
    <Modal
      title={isNew ? 'New user' : `Edit ${user.fullName}`}
      onClose={onClose}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button onClick={handleSave} disabled={form.busy}>{form.busy ? 'Saving…' : isNew ? 'Create user' : 'Save changes'}</Button>
        </>
      )}
    >
      <div className="space-y-4">
        {form.error && !Object.keys(form.error.fieldErrors).length && <Alert>{form.error.message}</Alert>}
        <Field label="E-mail address" htmlFor="email" error={form.fieldError('email')} hint={isNew ? undefined : 'The log-in name cannot be changed.'}>
          <Input type="email" disabled={!isNew} autoFocus={isNew} {...form.bind('email')} />
        </Field>
        <Field label="Full name" htmlFor="fullName" error={form.fieldError('fullName')}>
          <Input autoFocus={!isNew} {...form.bind('fullName')} />
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Role" htmlFor="role" error={form.fieldError('role')}>
            <Select {...form.bind('role')}>{ROLES.map((role) => <option key={role} value={role}>{label(role)}</option>)}</Select>
          </Field>
          <Field label="Department" htmlFor="department" error={form.fieldError('department')}>
            <Input {...form.bind('department')} />
          </Field>
        </div>
        {isNew ? (
          <Field label="Initial password" htmlFor="password" error={form.fieldError('password')} hint="At least 8 characters.">
            <Input type="password" autoComplete="new-password" {...form.bind('password')} />
          </Field>
        ) : (
          <Checkbox
            label="Account is active (inactive users cannot sign in)"
            checked={form.values.active}
            onChange={(e) => form.setValues((values) => ({ ...values, active: e.target.checked }))}
          />
        )}
      </div>
    </Modal>
  );
}

/**
 * Confirms a permanent deletion. Users linked to tickets, comments, history or assets cannot be
 * deleted (the API answers 409); the dialog then offers deactivation, which keeps all history.
 */
function DeleteUserDialog({ user, onClose, onDone }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const linked = error?.status === 409;

  async function run(action, message) {
    setBusy(true);
    setError(null);
    try {
      await action();
      onDone(message);
    } catch (caught) {
      setError(caught);
      setBusy(false);
    }
  }

  const handleDelete = () => run(() => deleteUser(user.id), `${user.fullName} was deleted.`);
  const handleDeactivate = () => run(
    () => updateUser(user.id, { fullName: user.fullName, role: user.role, department: user.department, active: false }),
    `${user.fullName} was deactivated. Their history is kept.`,
  );

  return (
    <Modal
      title="Delete user"
      onClose={onClose}
      width="max-w-md"
      footer={(
        <>
          <Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button>
          {linked
            ? user.active && <Button onClick={handleDeactivate} disabled={busy}>{busy ? 'Working…' : 'Deactivate instead'}</Button>
            : <Button variant="danger" onClick={handleDelete} disabled={busy}>{busy ? 'Deleting…' : 'Delete permanently'}</Button>}
        </>
      )}
    >
      <div className="space-y-3 text-sm">
        <div className="rounded-md border border-line bg-canvas px-3 py-2">
          <p className="font-medium text-ink">{user.fullName}</p>
          <p className="text-xs text-muted">{user.email}</p>
        </div>
        {!linked && <p className="text-muted">This permanently removes the account. It cannot be undone.</p>}
        {error && <Alert>{error.message}</Alert>}
        {linked && !user.active && <p className="text-muted">The account is already inactive; its history is kept.</p>}
      </div>
    </Modal>
  );
}

function PasswordModal({ user, onClose, onSaved }) {
  const form = useForm({ password: '' });

  async function handleSave() {
    const done = await form.submit(async () => {
      await resetPassword(user.id, form.values.password);
      return true;
    });
    if (done) {
      onSaved();
    }
  }

  return (
    <Modal
      title={`Set password for ${user.fullName}`}
      onClose={onClose}
      width="max-w-md"
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button onClick={handleSave} disabled={form.busy || form.values.password.length < 8}>Set password</Button>
        </>
      )}
    >
      <div className="space-y-3">
        {form.error && !form.fieldError('password') && <Alert>{form.error.message}</Alert>}
        <Field label="New password" htmlFor="password" error={form.fieldError('password')} hint="At least 8 characters. Share it with the user securely.">
          <Input type="password" autoComplete="new-password" autoFocus {...form.bind('password')} />
        </Field>
      </div>
    </Modal>
  );
}
