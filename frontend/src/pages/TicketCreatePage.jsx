import { useNavigate } from 'react-router';
import { fetchAssets } from '../api/assetsApi.js';
import { fetchCategories } from '../api/categoriesApi.js';
import { createTicket } from '../api/ticketsApi.js';
import { useAuth } from '../auth/AuthContext.jsx';
import Button from '../components/Button.jsx';
import { Field, Input, Select, Textarea, useForm } from '../components/Form.jsx';
import { PageHeader, Panel } from '../components/Layout.jsx';
import { UnsavedChangesDialog } from '../components/Modal.jsx';
import { Alert } from '../components/States.jsx';
import { useToast } from '../components/Toast.jsx';
import { useApi } from '../hooks/useApi.js';
import { useUnsavedChanges } from '../hooks/useUnsavedChanges.js';
import { isStaff, label, TICKET_PRIORITIES, toId } from '../utils/format.js';

export default function TicketCreatePage() {
  const navigate = useNavigate();
  const { user } = useAuth();
  const categories = useApi(fetchCategories, []);
  // Regular users only receive the assets assigned to them.
  const assets = useApi((signal) => fetchAssets({ size: 100, sort: 'assetTag' }, signal), []);
  const form = useForm({ title: '', description: '', priority: 'MEDIUM', categoryId: '', assetId: '' });
  const toast = useToast();
  const { values } = form;
  const dirty = Boolean(values.title.trim() || values.description.trim() || values.categoryId || values.assetId);
  const { blocker, allowNavigation } = useUnsavedChanges(dirty);

  async function handleSubmit(event) {
    event.preventDefault();
    const ticket = await form.submit(() => createTicket({
      title: form.values.title,
      description: form.values.description,
      priority: form.values.priority,
      categoryId: toId(form.values.categoryId),
      assetId: toId(form.values.assetId),
    }));
    if (ticket) {
      allowNavigation();
      toast.success(`Ticket #${ticket.id} was created.`);
      navigate(`/tickets/${ticket.id}`);
    }
  }

  return (
    <>
      <PageHeader back={{ to: '/tickets', label: 'Tickets' }} title="New ticket" description="Describe the problem or request as precisely as possible." />
      <Panel className="max-w-3xl">
        <form onSubmit={handleSubmit} className="space-y-4" noValidate>
          {form.error && !Object.keys(form.error.fieldErrors).length && <Alert>{form.error.message}</Alert>}
          <Field label="Title" htmlFor="title" error={form.fieldError('title')}>
            <Input maxLength={200} placeholder="e.g. Laptop does not connect to Wi-Fi" autoFocus {...form.bind('title')} />
          </Field>
          <Field label="Description" htmlFor="description" error={form.fieldError('description')}>
            <Textarea rows={6} placeholder="What happened, since when, and what have you already tried?" {...form.bind('description')} />
          </Field>
          <div className="grid gap-4 sm:grid-cols-3">
            <Field label="Category" htmlFor="categoryId" error={form.fieldError('categoryId')}>
              <Select {...form.bind('categoryId')}>
                <option value="">Select…</option>
                {categories.data?.filter((category) => category.active).map((category) => (
                  <option key={category.id} value={category.id}>{category.name}</option>
                ))}
              </Select>
            </Field>
            <Field label="Priority" htmlFor="priority" error={form.fieldError('priority')}>
              <Select {...form.bind('priority')}>
                {TICKET_PRIORITIES.map((priority) => <option key={priority} value={priority}>{label(priority)}</option>)}
              </Select>
            </Field>
            <Field
              label="Affected device (optional)"
              htmlFor="assetId"
              hint={isStaff(user) ? undefined : 'Only devices assigned to you are listed.'}
            >
              <Select {...form.bind('assetId')}>
                <option value="">None</option>
                {assets.data?.content.map((asset) => (
                  <option key={asset.id} value={asset.id}>{asset.assetTag} · {asset.name}</option>
                ))}
              </Select>
            </Field>
          </div>
          <div className="flex justify-end gap-2 border-t border-line pt-4">
            <Button variant="secondary" onClick={() => navigate('/tickets')}>Cancel</Button>
            <Button type="submit" disabled={form.busy}>{form.busy ? 'Creating…' : 'Create ticket'}</Button>
          </div>
        </form>
      </Panel>
      <UnsavedChangesDialog blocker={blocker} />
    </>
  );
}
