import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import {
  addNetworkInterface, deleteAsset, deleteNetworkInterface, fetchAsset, updateNetworkInterface,
} from '../api/assetsApi.js';
import { fetchTickets } from '../api/ticketsApi.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { AssetStatusBadge, Badge, PriorityBadge, TicketStatusBadge } from '../components/Badge.jsx';
import Button, { ButtonLink } from '../components/Button.jsx';
import { Field, Input, Select, useForm } from '../components/Form.jsx';
import { DetailItem, PageHeader, Panel, tableClasses as t } from '../components/Layout.jsx';
import { ConfirmDialog, Modal } from '../components/Modal.jsx';
import { Alert, EmptyState, ErrorState, LoadingState } from '../components/States.jsx';
import { useApi } from '../hooks/useApi.js';
import { formatDate, formatDateTime, IP_ASSIGNMENTS, isStaff, label } from '../utils/format.js';
import { WarrantyDate } from './AssetsPage.jsx';

export default function AssetDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const staff = isStaff(user);
  const asset = useApi((signal) => fetchAsset(id, signal), [id]);
  const tickets = useApi((signal) => fetchTickets({ assetId: id, size: 10, sort: 'createdAt,desc' }, signal), [id]);
  // null = closed, {} = new interface, an interface object = edit that interface
  const [editedInterface, setEditedInterface] = useState(null);
  const [interfaceToDelete, setInterfaceToDelete] = useState(null);
  const [deletingAsset, setDeletingAsset] = useState(false);

  if (asset.loading && !asset.data) {
    return <LoadingState label="Loading asset…" />;
  }
  if (asset.error?.status === 404) {
    return (
      <EmptyState
        icon="asset"
        title="Asset not found"
        message="It does not exist or is not assigned to you."
        action={<ButtonLink to="/assets" variant="secondary">Back to assets</ButtonLink>}
      />
    );
  }
  if (asset.error) {
    return <ErrorState error={asset.error} onRetry={asset.reload} />;
  }

  const current = asset.data;

  return (
    <>
      <PageHeader
        back={{ to: '/assets', label: 'Assets' }}
        title={<span className="flex flex-wrap items-center gap-3"><span className="font-mono">{current.assetTag}</span><span className="font-normal text-muted">{current.name}</span></span>}
        description={`${label(current.assetType)}${current.location ? ` · ${current.location}` : ''}`}
        actions={staff && (
          <>
            <ButtonLink to={`/assets/${current.id}/edit`} variant="secondary" icon="edit">Edit</ButtonLink>
            {user.role === 'ADMIN' && <Button variant="secondary" icon="trash" onClick={() => setDeletingAsset(true)}>Delete</Button>}
          </>
        )}
      />

      <div className="grid gap-6 lg:grid-cols-3">
        <Panel title="Details">
          <dl className="-my-2 divide-y divide-line">
            <DetailItem label="Status"><AssetStatusBadge status={current.status} /></DetailItem>
            <DetailItem label="Assigned to">{current.assignedUser?.fullName ?? <span className="text-muted">Nobody</span>}</DetailItem>
            <DetailItem label="Manufacturer">{current.manufacturer ?? '—'}</DetailItem>
            <DetailItem label="Model">{current.model ?? '—'}</DetailItem>
            <DetailItem label="Serial number"><span className="font-mono text-xs">{current.serialNumber ?? '—'}</span></DetailItem>
            <DetailItem label="Purchased">{formatDate(current.purchaseDate)}</DetailItem>
            <DetailItem label="Warranty until"><WarrantyDate value={current.warrantyExpiresOn} /></DetailItem>
            <DetailItem label="Last update">{formatDateTime(current.updatedAt)}</DetailItem>
          </dl>
          {current.notes && <p className="mt-4 whitespace-pre-line border-t border-line pt-3 text-sm text-muted">{current.notes}</p>}
        </Panel>

        <div className="space-y-6 lg:col-span-2">
          <Panel
            title="Network interfaces"
            padded={false}
            actions={staff && <Button size="sm" variant="secondary" icon="plus" onClick={() => setEditedInterface({})}>Add interface</Button>}
          >
            {current.networkInterfaces.length === 0 ? (
              <EmptyState icon="network" title="No network interfaces" message="Add the adapters of this device to track its IP and MAC addresses." />
            ) : (
              <div className={t.wrapper}>
                <table className={t.table}>
                  <thead className={t.head}>
                    <tr>
                      <th className={t.th}>Interface</th>
                      <th className={t.th}>MAC address</th>
                      <th className={t.th}>IP address</th>
                      <th className={t.th}>Assignment</th>
                      <th className={t.th}>Hostname</th>
                      {staff && <th className={t.th}><span className="sr-only">Actions</span></th>}
                    </tr>
                  </thead>
                  <tbody>
                    {current.networkInterfaces.map((nic) => (
                      <tr key={nic.id} className={t.row}>
                        <td className={`${t.td} font-medium`}>{nic.interfaceName}</td>
                        <td className={`${t.td} font-mono text-xs`}>{nic.macAddress}</td>
                        <td className={`${t.td} font-mono text-xs`}>{nic.ipAddress ?? <span className="font-sans text-muted">—</span>}</td>
                        <td className={t.td}><Badge tone={nic.ipAssignment === 'STATIC' ? 'blue' : 'neutral'}>{label(nic.ipAssignment)}</Badge></td>
                        <td className={`${t.td} font-mono text-xs`}>{nic.hostname ?? <span className="font-sans text-muted">—</span>}</td>
                        {staff && (
                          <td className={`${t.td} text-right`}>
                            <div className="flex justify-end gap-1">
                              <Button size="sm" variant="ghost" icon="edit" aria-label={`Edit ${nic.interfaceName}`} onClick={() => setEditedInterface(nic)} />
                              <Button size="sm" variant="ghost" icon="trash" aria-label={`Delete ${nic.interfaceName}`} onClick={() => setInterfaceToDelete(nic)} />
                            </div>
                          </td>
                        )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Panel>

          <Panel title="Related tickets" padded={false}>
            {tickets.error && <ErrorState error={tickets.error} onRetry={tickets.reload} />}
            {tickets.loading && !tickets.data && <LoadingState label="Loading tickets…" />}
            {tickets.data?.content.length === 0 && <p className="px-4 py-6 text-center text-sm text-muted">No tickets reference this device.</p>}
            {tickets.data?.content.length > 0 && (
              <ul className="divide-y divide-line">
                {tickets.data.content.map((ticket) => (
                  <li key={ticket.id} className="flex flex-wrap items-center justify-between gap-2 px-4 py-2.5">
                    <Link to={`/tickets/${ticket.id}`} className="min-w-0 text-sm text-ink hover:text-primary">
                      <span className="mr-2 font-mono text-xs text-muted">#{ticket.id}</span>{ticket.title}
                    </Link>
                    <span className="flex gap-2"><PriorityBadge priority={ticket.priority} /><TicketStatusBadge status={ticket.status} /></span>
                  </li>
                ))}
              </ul>
            )}
          </Panel>
        </div>
      </div>

      {editedInterface && (
        <InterfaceModal
          assetId={current.id}
          networkInterface={editedInterface}
          onClose={() => setEditedInterface(null)}
          onSaved={() => { setEditedInterface(null); asset.reload(); }}
        />
      )}
      {interfaceToDelete && (
        <ConfirmDialog
          title="Remove network interface"
          message={`Remove ${interfaceToDelete.interfaceName} (${interfaceToDelete.macAddress}) from ${current.assetTag}?`}
          confirmLabel="Remove"
          onClose={() => setInterfaceToDelete(null)}
          onConfirm={async () => {
            await deleteNetworkInterface(current.id, interfaceToDelete.id);
            setInterfaceToDelete(null);
            asset.reload();
          }}
        />
      )}
      {deletingAsset && (
        <ConfirmDialog
          title="Delete asset"
          message={`${current.assetTag} will be deleted permanently. Assets with ticket history cannot be deleted; retire them instead.`}
          confirmLabel="Delete asset"
          onClose={() => setDeletingAsset(false)}
          onConfirm={async () => { await deleteAsset(current.id); navigate('/assets', { replace: true }); }}
        />
      )}
    </>
  );
}

function InterfaceModal({ assetId, networkInterface, onClose, onSaved }) {
  const isNew = !networkInterface.id;
  const form = useForm({
    interfaceName: networkInterface.interfaceName ?? '',
    macAddress: networkInterface.macAddress ?? '',
    ipAddress: networkInterface.ipAddress ?? '',
    ipAssignment: networkInterface.ipAssignment ?? 'DHCP',
    hostname: networkInterface.hostname ?? '',
  });

  async function handleSave() {
    const body = { ...form.values, ipAddress: form.values.ipAddress || null, hostname: form.values.hostname || null };
    const saved = await form.submit(() => (isNew
      ? addNetworkInterface(assetId, body)
      : updateNetworkInterface(assetId, networkInterface.id, body)));
    if (saved) {
      onSaved();
    }
  }

  return (
    <Modal
      title={isNew ? 'Add network interface' : `Edit ${networkInterface.interfaceName}`}
      onClose={onClose}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button onClick={handleSave} disabled={form.busy}>{form.busy ? 'Saving…' : 'Save interface'}</Button>
        </>
      )}
    >
      <div className="space-y-4">
        {form.error && !Object.keys(form.error.fieldErrors).length && <Alert>{form.error.message}</Alert>}
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Interface name" htmlFor="interfaceName" error={form.fieldError('interfaceName')} hint="e.g. eth0, Wi-Fi">
            <Input autoFocus {...form.bind('interfaceName')} />
          </Field>
          <Field label="MAC address" htmlFor="macAddress" error={form.fieldError('macAddress')} hint="AA:BB:CC:DD:EE:FF or AA-BB-…">
            <Input className="font-mono" {...form.bind('macAddress')} />
          </Field>
          <Field label="IP assignment" htmlFor="ipAssignment">
            <Select {...form.bind('ipAssignment')}>
              {IP_ASSIGNMENTS.map((value) => <option key={value} value={value}>{label(value)}</option>)}
            </Select>
          </Field>
          <Field
            label="IP address"
            htmlFor="ipAddress"
            error={form.fieldError('ipAddress')}
            hint={form.values.ipAssignment === 'STATIC' ? 'Required for static assignments' : 'Optional, last known address'}
          >
            <Input className="font-mono" {...form.bind('ipAddress')} />
          </Field>
          <Field label="Hostname" htmlFor="hostname" error={form.fieldError('hostname')} className="sm:col-span-2">
            <Input className="font-mono" {...form.bind('hostname')} />
          </Field>
        </div>
      </div>
    </Modal>
  );
}
