import { Link, useSearchParams } from 'react-router';
import { fetchDashboard } from '../api/dashboardApi.js';
import { ASSET_STATUS_TONE, PRIORITY_TONE, TICKET_STATUS_TONE } from '../components/Badge.jsx';
import Button from '../components/Button.jsx';
import { BarChart, TrendChart } from '../components/Charts.jsx';
import Icon from '../components/Icon.jsx';
import { PageHeader, Panel, tableClasses as t } from '../components/Layout.jsx';
import { EmptyState, ErrorState, LoadingState } from '../components/States.jsx';
import { useApi } from '../hooks/useApi.js';
import { daysUntil, formatDate, formatHours, label } from '../utils/format.js';

const RANGES = [
  { value: '7', label: '7 days' },
  { value: '30', label: '30 days' },
  { value: '90', label: '90 days' },
  { value: 'all', label: 'All time' },
];
const DEFAULT_RANGE = '30';

/** A key figure; with `to` the whole tile opens the matching ticket list. */
const KPI_TONES = {
  primary: { card: 'border-primary/25 bg-primary-soft', title: 'text-primary', icon: 'bg-primary-solid' },
  orange: { card: 'border-orange/25 bg-orange-soft', title: 'text-orange', icon: 'bg-orange-solid' },
  red: { card: 'border-crimson/30 bg-crimson-soft', title: 'text-crimson', icon: 'bg-crimson-solid' },
  green: { card: 'border-success/25 bg-success-soft', title: 'text-success', icon: 'bg-success-solid' },
  blue: { card: 'border-corporate/25 bg-corporate-soft', title: 'text-corporate', icon: 'bg-corporate-solid' },
};

function KpiTile({ title, value, hint, to, icon, tone = 'primary' }) {
  const colors = KPI_TONES[tone];
  const content = (
    <div className={`group flex h-full flex-col rounded-xl border p-5 shadow-sm transition-all duration-200
      ${colors.card} ${to ? 'hover:-translate-y-0.5 hover:shadow-md' : ''}`}
    >
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className={`text-sm font-semibold ${colors.title}`}>{title}</p>
          <p className="mt-2 text-[38px] font-bold leading-none tabular-nums tracking-tight text-ink">{value}</p>
        </div>
        <span className={`flex h-12 w-12 shrink-0 items-center justify-center rounded-xl text-white shadow-sm ${colors.icon}`}>
          <Icon name={icon} className="h-6 w-6" />
        </span>
      </div>
      {hint && <p className="mt-3 text-sm text-muted">{hint}</p>}
    </div>
  );
  return to
    ? <Link to={to} className="block rounded-lg" title={`Show: ${title.toLowerCase()}`}>{content}</Link>
    : content;
}

function toBars(counts, tones, linkFor) {
  return Object.entries(counts).map(([key, value]) => ({
    key, label: label(key), value, tone: tones[key], to: linkFor ? linkFor(key) : undefined,
  }));
}

/** Helpdesk statistics for staff, refreshed every minute while the tab is visible. */
export default function DashboardPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const range = RANGES.some((option) => option.value === searchParams.get('range')) ? searchParams.get('range') : DEFAULT_RANGE;
  const days = range === 'all' ? undefined : Number(range);
  const { data, error, loading, reload } = useApi((signal) => fetchDashboard(days, signal), [range], { refreshInterval: 60_000 });
  const rangeLabel = range === 'all' ? 'all time' : `last ${range} days`;

  const header = (
    <PageHeader
      title="Dashboard"
      description="Live helpdesk and inventory figures, refreshed automatically."
      actions={(
        <>
          <div role="radiogroup" aria-label="Date range" className="flex rounded-md border border-line bg-surface p-0.5">
            {RANGES.map((option) => (
              <button
                key={option.value}
                type="button"
                role="radio"
                aria-checked={range === option.value}
                onClick={() => setSearchParams(option.value === DEFAULT_RANGE ? {} : { range: option.value })}
                className={`rounded-md px-3 py-1.5 text-sm font-semibold transition-colors ${range === option.value
                  ? 'bg-primary-solid text-white shadow-sm' : 'text-muted hover:bg-primary-soft hover:text-primary'}`}
              >
                {option.label}
              </button>
            ))}
          </div>
          <Button variant="secondary" icon="refresh" onClick={reload} disabled={loading} title="Refresh now">Refresh</Button>
        </>
      )}
    />
  );

  if (error) {
    return <>{header}<ErrorState error={error} onRetry={reload} /></>;
  }
  if (!data) {
    return (
      <>
        {header}
        <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
          {[0, 1, 2, 3].map((index) => <div key={index} className="h-[132px] animate-pulse rounded-xl border border-line bg-surface" aria-hidden="true" />)}
        </div>
        <LoadingState label="Loading statistics…" />
      </>
    );
  }

  const critical = data.unresolvedTicketsByPriority.CRITICAL;
  const workload = data.technicianWorkload.map((row) => ({
    key: row.userId, label: row.fullName, value: row.unresolvedTickets, tone: 'primary', to: `/tickets?open=true&assignment=${row.userId}`,
  }));

  return (
    <>
      {header}
      <div className={`grid grid-cols-2 gap-4 lg:grid-cols-5 ${loading ? 'opacity-70' : ''}`}>
        <KpiTile icon="ticket" title="Open tickets" value={data.openTickets} hint="Open, in progress or on hold" to="/tickets?open=true" tone="primary" />
        <KpiTile icon="user" title="Unassigned" value={data.unassignedUnresolvedTickets} hint="Waiting for a technician" to="/tickets?open=true&assignment=unassigned" tone="orange" />
        <KpiTile icon="alert" title="Critical" value={critical} hint="Unresolved critical incidents" to="/tickets?open=true&priority=CRITICAL" tone="red" />
        <KpiTile icon="check" title="Resolved" value={data.resolvedInRange} hint={`In the ${rangeLabel}`} to={data.rangeStart ? `/tickets?resolvedSince=${data.rangeStart}` : '/tickets?resolved=true'} tone="green" />
        <KpiTile icon="clock" title="Avg. resolution" value={formatHours(data.averageResolutionHours)} hint={`Tickets resolved, ${rangeLabel}`} tone="blue" />
      </div>

      <Panel title={`Ticket trend · ${rangeLabel}`} className="mt-6" actions={<span className="text-xs text-muted">{data.createdInRange} created · {data.resolvedInRange} resolved</span>}>
        <TrendChart points={data.trend} unit={data.trendUnit} />
      </Panel>

      <div className="mt-6 grid gap-6 lg:grid-cols-3">
        <Panel title="Tickets by status">
          <BarChart items={toBars(data.ticketsByStatus, TICKET_STATUS_TONE, (key) => `/tickets?status=${key}`)} emptyMessage="No tickets yet." />
        </Panel>
        <Panel title="Open tickets by priority">
          <BarChart items={toBars(data.unresolvedTicketsByPriority, PRIORITY_TONE, (key) => `/tickets?open=true&priority=${key}`)} emptyMessage="No open tickets." />
        </Panel>
        <Panel title="Technician workload">
          <BarChart items={workload} emptyMessage="No open ticket is assigned to anyone yet." />
        </Panel>
      </div>

      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <Panel title="Assets by status">
          <BarChart items={toBars(data.assetsByStatus, ASSET_STATUS_TONE, (key) => `/assets?status=${key}`)} emptyMessage="No assets yet." />
        </Panel>

        <Panel title="Warranties expiring within 30 days" padded={false}>
          {data.warrantiesExpiringSoon.length === 0 ? (
            <EmptyState icon="check" title="Nothing expiring soon" message="No active asset has a warranty ending in the next 30 days." />
          ) : (
            <div className={t.wrapper}>
              <table className="w-full text-left text-sm">
                <thead className={t.head}>
                  <tr><th className={t.th}>Asset</th><th className={t.th}>Expires</th><th className={`${t.th} text-right`}>Days left</th></tr>
                </thead>
                <tbody>
                  {data.warrantiesExpiringSoon.map((asset) => {
                    const left = daysUntil(asset.warrantyExpiresOn);
                    return (
                      <tr key={asset.assetId} className={t.row}>
                        <td className={t.td}>
                          <Link to={`/assets/${asset.assetId}`} className="font-mono text-xs text-primary hover:underline">{asset.assetTag}</Link>
                          <span className="ml-2 text-muted">{asset.name}</span>
                        </td>
                        <td className={t.td}>{formatDate(asset.warrantyExpiresOn)}</td>
                        <td className={`${t.td} text-right tabular-nums`}>
                          <span className={`inline-flex items-center gap-1 ${left <= 14 ? 'font-medium text-crimson' : ''}`}>
                            {left <= 14 && <Icon name="alert" className="h-3.5 w-3.5" />}
                            {left}
                            {left <= 14 && <span className="sr-only">(soon)</span>}
                          </span>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </Panel>
      </div>
    </>
  );
}
