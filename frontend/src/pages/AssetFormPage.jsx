import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { createAsset, fetchAsset, updateAsset } from '../api/assetsApi.js';
import { fetchUsers } from '../api/usersApi.js';
import { useAuth } from '../auth/AuthContext.jsx';
import Button from '../components/Button.jsx';
import { Field, Input, Select, Textarea, useForm } from '../components/Form.jsx';
import { PageHeader, Panel } from '../components/Layout.jsx';
import { UnsavedChangesDialog } from '../components/Modal.jsx';
import { useToast } from '../components/Toast.jsx';
import { useUnsavedChanges } from '../hooks/useUnsavedChanges.js';
import { Alert, ErrorState, LoadingState } from '../components/States.jsx';
import { useApi } from '../hooks/useApi.js';
import { ASSET_STATUSES, ASSET_TYPES, blankToNull, label, toId } from '../utils/format.js';

const EMPTY_ASSET = {
  assetTag: '', name: '', assetType: 'LAPTOP', status: 'IN_STOCK', manufacturer: '', model: '',
  serialNumber: '', location: '', assignedUserId: '', purchaseDate: '', warrantyExpiresOn: '', notes: '',
};

/** Converts an API asset into form values (all strings, '' for empty). */
function toFormValues(asset) {
  const values = { ...EMPTY_ASSET };
  Object.keys(EMPTY_ASSET).forEach((key) => {
    if (asset[key] !== null && asset[key] !== undefined) {
      values[key] = asset[key];
    }
  });
  values.assignedUserId = asset.assignedUser ? String(asset.assignedUser.id) : '';
  return values;
}

/** Create (/assets/new) or edit (/assets/:id/edit) an asset. Staff only. */
export default function AssetFormPage() {
  const { id } = useParams();
  const isNew = !id;
  const navigate = useNavigate();
  const { user } = useAuth();
  const isAdmin = user.role === 'ADMIN';
  const existing = useApi((signal) => (isNew ? Promise.resolve(null) : fetchAsset(id, signal)), [id]);
  // Only administrators may list users; technicians keep the current assignment.
  const users = useApi((signal) => (isAdmin
    ? fetchUsers({ active: true, size: 100, sort: 'fullName' }, signal)
    : Promise.resolve(null)), [isAdmin]);
  const form = useForm(EMPTY_ASSET);
  const { setValues } = form;
  const toast = useToast();
  // Values as loaded; any difference counts as an unsaved change.
  const [baseline, setBaseline] = useState(EMPTY_ASSET);
  const { blocker, allowNavigation } = useUnsavedChanges(JSON.stringify(form.values) !== JSON.stringify(baseline));

  useEffect(() => {
    if (existing.data) {
      const loaded = toFormValues(existing.data);
      setValues(loaded);
      setBaseline(loaded);
    }
  }, [existing.data, setValues]);

  if (existing.loading) {
    return <LoadingState label="Loading asset…" />;
  }
  if (existing.error) {
    return <ErrorState error={existing.error} onRetry={existing.reload} />;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    const body = Object.fromEntries(Object.entries(form.values).map(([key, value]) => [key, blankToNull(value)]));
    body.assignedUserId = toId(form.values.assignedUserId);
    const saved = await form.submit(() => (isNew ? createAsset(body) : updateAsset(id, body)));
    if (saved) {
      allowNavigation();
      toast.success(`${saved.assetTag} was saved.`);
      navigate(`/assets/${saved.id}`);
    }
  }

  const backTo = isNew ? '/assets' : `/assets/${id}`;
  const currentAssignee = existing.data?.assignedUser;

  return (
    <>
      <PageHeader
        back={{ to: backTo, label: isNew ? 'Assets' : existing.data.assetTag }}
        title={isNew ? 'New asset' : `Edit ${existing.data.assetTag}`}
      />
      <Panel className="max-w-4xl">
        <form onSubmit={handleSubmit} className="space-y-6" noValidate>
          {form.error && <Alert>{Object.keys(form.error.fieldErrors).length ? 'Please correct the highlighted fields.' : form.error.message}</Alert>}

          <fieldset className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <legend className="mb-3 text-xs font-semibold uppercase tracking-wide text-muted">Identification</legend>
            <Field label="Asset tag" htmlFor="assetTag" error={form.fieldError('assetTag')} hint="e.g. TD-LAP-0042">
              <Input className="font-mono uppercase" {...form.bind('assetTag')} />
            </Field>
            <Field label="Name" htmlFor="name" error={form.fieldError('name')} className="lg:col-span-3">
              <Input {...form.bind('name')} />
            </Field>
            <Field label="Type" htmlFor="assetType">
              <Select {...form.bind('assetType')}>{ASSET_TYPES.map((v) => <option key={v} value={v}>{label(v)}</option>)}</Select>
            </Field>
            <Field label="Status" htmlFor="status">
              <Select {...form.bind('status')}>{ASSET_STATUSES.map((v) => <option key={v} value={v}>{label(v)}</option>)}</Select>
            </Field>
            <Field label="Location" htmlFor="location" error={form.fieldError('location')} className="lg:col-span-2">
              <Input {...form.bind('location')} />
            </Field>
          </fieldset>

          <fieldset className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <legend className="mb-3 text-xs font-semibold uppercase tracking-wide text-muted">Hardware and assignment</legend>
            <Field label="Manufacturer" htmlFor="manufacturer"><Input {...form.bind('manufacturer')} /></Field>
            <Field label="Model" htmlFor="model"><Input {...form.bind('model')} /></Field>
            <Field label="Serial number" htmlFor="serialNumber" error={form.fieldError('serialNumber')}>
              <Input className="font-mono" {...form.bind('serialNumber')} />
            </Field>
            <Field
              label="Assigned to"
              htmlFor="assignedUserId"
              hint={isAdmin ? undefined : 'Only administrators can change the assigned user.'}
            >
              {isAdmin ? (
                <Select {...form.bind('assignedUserId')}>
                  <option value="">Nobody</option>
                  {users.data?.content.map((person) => <option key={person.id} value={person.id}>{person.fullName}</option>)}
                </Select>
              ) : (
                <Input id="assignedUserId" value={currentAssignee?.fullName ?? 'Nobody'} disabled />
              )}
            </Field>
            <Field label="Purchase date" htmlFor="purchaseDate"><Input type="date" {...form.bind('purchaseDate')} /></Field>
            <Field label="Warranty until" htmlFor="warrantyExpiresOn"><Input type="date" {...form.bind('warrantyExpiresOn')} /></Field>
          </fieldset>

          <Field label="Notes" htmlFor="notes" error={form.fieldError('notes')}>
            <Textarea rows={3} {...form.bind('notes')} />
          </Field>

          <div className="flex justify-end gap-2 border-t border-line pt-4">
            <Button variant="secondary" onClick={() => navigate(backTo)}>Cancel</Button>
            <Button type="submit" disabled={form.busy}>{form.busy ? 'Saving…' : isNew ? 'Create asset' : 'Save changes'}</Button>
          </div>
        </form>
      </Panel>
      <UnsavedChangesDialog blocker={blocker} />
    </>
  );
}
