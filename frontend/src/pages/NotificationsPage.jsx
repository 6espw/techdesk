import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { fetchNotifications, fetchNotificationSettings, sendTestEmail } from '../api/notificationsApi.js';
import { Badge } from '../components/Badge.jsx';
import Button from '../components/Button.jsx';
import { Field, Select } from '../components/Form.jsx';
import { DetailItem, PageHeader, Pagination, Panel, tableClasses as t } from '../components/Layout.jsx';
import { Alert, EmptyState, ErrorState, LoadingState } from '../components/States.jsx';
import { useApi } from '../hooks/useApi.js';
import { formatDateTime, label } from '../utils/format.js';

const PAGE_SIZE = 20;
const EMAIL_STATUSES = ['PENDING', 'ACCEPTED', 'FAILED', 'SKIPPED'];
const STATUS_TONES = { PENDING: 'blue', ACCEPTED: 'green', FAILED: 'red', SKIPPED: 'neutral' };
// "Accepted" only means the SMTP server took the message; inbox delivery cannot be confirmed.
const STATUS_LABELS = { PENDING: 'Pending', ACCEPTED: 'Accepted by SMTP', FAILED: 'Failed', SKIPPED: 'Skipped' };

/** E-mail notification settings, test e-mail and delivery history (administrators only). */
export default function NotificationsPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const status = searchParams.get('status') ?? '';
  const page = Number(searchParams.get('page') ?? 0);
  const settings = useApi((signal) => fetchNotificationSettings(signal), []);
  const history = useApi((signal) => fetchNotifications({
    status: status || undefined, page, size: PAGE_SIZE, sort: 'createdAt,desc',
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
      <PageHeader title="Notifications" description="E-mail delivery settings, test messages and history." />

      {settings.error && <ErrorState error={settings.error} onRetry={settings.reload} />}
      {settings.loading && !settings.data && <LoadingState label="Loading settings…" />}
      {settings.data && (
        <div className="mb-6 grid gap-4 lg:grid-cols-3">
          <SettingsPanel settings={settings.data} />
          <TestEmailPanel settings={settings.data} onSent={history.reload} />
        </div>
      )}

      <section className="rounded-xl border border-line bg-surface shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line p-3">
          <h2 className="px-1 text-sm font-semibold text-ink">E-mail history</h2>
          <div className="flex items-center gap-2">
            <Select aria-label="Delivery status" className="w-auto" value={status} onChange={(e) => setFilter('status', e.target.value)}>
              <option value="">All statuses</option>
              {EMAIL_STATUSES.map((value) => <option key={value} value={value}>{STATUS_LABELS[value]}</option>)}
            </Select>
            <Button variant="secondary" icon="refresh" onClick={history.reload}>Refresh</Button>
          </div>
        </div>

        {history.error && <ErrorState error={history.error} onRetry={history.reload} />}
        {!history.error && history.loading && !history.data && <LoadingState label="Loading history…" />}
        {history.data?.content.length === 0 && (
          <EmptyState icon="mail" title="No e-mails yet" message="Notifications appear here once tickets or accounts change." />
        )}
        {history.data?.content.length > 0 && (
          <>
            <div className={`${t.wrapper} ${history.loading ? 'opacity-60' : ''}`}>
              <table className={t.table}>
                <thead className={t.head}>
                  <tr>
                    <th className={t.th}>Created</th>
                    <th className={t.th}>Type</th>
                    <th className={t.th}>Recipient</th>
                    <th className={t.th}>Subject</th>
                    <th className={t.th}>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {history.data.content.map((mail) => (
                    <tr key={mail.id} className={t.row}>
                      <td className={`${t.td} whitespace-nowrap text-muted`}>{formatDateTime(mail.createdAt)}</td>
                      <td className={`${t.td} whitespace-nowrap`}>{label(mail.type)}</td>
                      <td className={t.td}>{mail.recipientEmail}</td>
                      <td className={t.td}>
                        {mail.ticketId
                          ? <Link to={`/tickets/${mail.ticketId}`} className="text-corporate hover:underline">{mail.subject}</Link>
                          : mail.subject}
                      </td>
                      <td className={t.td}>
                        <Badge tone={STATUS_TONES[mail.status]} dot>{STATUS_LABELS[mail.status]}</Badge>
                        <p className="mt-1 text-xs text-muted">
                          {mail.sentAt && `${formatDateTime(mail.sentAt)} · `}
                          {mail.attempts > 0 && `${mail.attempts} attempt${mail.attempts > 1 ? 's' : ''}`}
                          {mail.lastError && <span className="block max-w-xs truncate" title={mail.lastError}>{mail.lastError}</span>}
                        </p>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination {...history.data} size={PAGE_SIZE} onChange={(next) => setFilter('page', String(next))} />
          </>
        )}
      </section>
    </>
  );
}

function SettingsPanel({ settings }) {
  return (
    <Panel
      title="Delivery settings"
      className="lg:col-span-2"
      actions={settings.deliveryEnabled ? <Badge tone="green" dot>Delivery enabled</Badge> : <Badge tone="neutral" dot>Delivery disabled</Badge>}
    >
      <dl className="grid gap-x-8 sm:grid-cols-2">
        <DetailItem label="SMTP server">{settings.smtpHost ? `${settings.smtpHost}:${settings.smtpPort}` : 'Not configured'}</DetailItem>
        <DetailItem label="Sender">{settings.senderAddress ? `${settings.senderName} <${settings.senderAddress}>` : 'Not configured'}</DetailItem>
        <DetailItem label="Escalation">
          Unassigned after {settings.unassignedAfterHours} h · overdue after {settings.overdueAfterHours} h
        </DetailItem>
        <DetailItem label="Warranty alerts">{settings.warrantyAlertDays} days before expiry</DetailItem>
        <DetailItem label="Allowed recipients">
          {settings.allowedRecipients.length ? settings.allowedRecipients.join(', ') : 'None'}
        </DetailItem>
      </dl>
      <p className="mt-4 border-t border-line pt-3 text-xs text-muted">
        Configuration comes from the server environment (.env). Only allowlisted addresses ever receive e-mail;
        synthetic example.com accounts never do. Messages are marked as TechDesk test notifications.
      </p>
    </Panel>
  );
}

function TestEmailPanel({ settings, onSent }) {
  const [recipient, setRecipient] = useState(settings.allowedRecipients[0] ?? '');
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState(null);
  const [error, setError] = useState(null);
  const canSend = settings.deliveryEnabled && settings.allowedRecipients.length > 0;

  async function handleSend() {
    setBusy(true);
    setError(null);
    setResult(null);
    try {
      setResult(await sendTestEmail(recipient));
      onSent();
    } catch (caught) {
      setError(caught);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Panel title="Send test e-mail">
      <div className="space-y-3">
        {!settings.deliveryEnabled && (
          <p className="text-sm text-muted">E-mail delivery is disabled. Set <code className="font-mono text-xs">TECHDESK_MAIL_ENABLED=true</code> and restart the backend.</p>
        )}
        {settings.deliveryEnabled && settings.allowedRecipients.length === 0 && (
          <p className="text-sm text-muted">Add a consenting recipient to <code className="font-mono text-xs">TECHDESK_MAIL_ALLOWED_RECIPIENTS</code>.</p>
        )}
        <Field label="Recipient" htmlFor="testRecipient">
          <Select id="testRecipient" value={recipient} onChange={(e) => setRecipient(e.target.value)} disabled={!canSend}>
            {settings.allowedRecipients.map((address) => <option key={address} value={address}>{address}</option>)}
          </Select>
        </Field>
        {error && <Alert>{error.message}</Alert>}
        {result && (
          <Alert tone={result.status === 'ACCEPTED' ? 'success' : 'error'}>
            {result.status === 'ACCEPTED'
              ? 'Accepted by the SMTP server. Inbox delivery is not confirmed; check the mailbox.'
              : `${STATUS_LABELS[result.status]}: ${result.lastError ?? 'see history'}`}
          </Alert>
        )}
        <Button icon="mail" onClick={handleSend} disabled={!canSend || busy || !recipient}>
          {busy ? 'Sending…' : 'Send test e-mail'}
        </Button>
      </div>
    </Panel>
  );
}
