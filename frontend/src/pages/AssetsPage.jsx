import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { fetchAssets } from '../api/assetsApi.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { AssetStatusBadge } from '../components/Badge.jsx';
import { ButtonLink } from '../components/Button.jsx';
import { Input, Select } from '../components/Form.jsx';
import Icon from '../components/Icon.jsx';
import { PageHeader, Pagination, tableClasses as t } from '../components/Layout.jsx';
import { EmptyState, ErrorState, LoadingState } from '../components/States.jsx';
import { useApi } from '../hooks/useApi.js';
import { ASSET_STATUSES, ASSET_TYPES, daysUntil, formatDate, isStaff, label } from '../utils/format.js';

const PAGE_SIZE = 20;

export function WarrantyDate({ value }) {
  if (!value) {
    return <span className="text-muted">—</span>;
  }
  const expired = daysUntil(value) < 0;
  return <span className={expired ? 'font-medium text-crimson' : ''}>{formatDate(value)}{expired && ' (expired)'}</span>;
}

export default function AssetsPage() {
  const { user } = useAuth();
  const staff = isStaff(user);
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = Object.fromEntries(searchParams);
  const page = Number(filters.page ?? 0);
  const [searchText, setSearchText] = useState(filters.search ?? '');

  const assets = useApi((signal) => fetchAssets({
    type: filters.type,
    status: filters.status,
    search: filters.search,
    page,
    size: PAGE_SIZE,
    sort: 'assetTag',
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

  const hasFilters = ['type', 'status', 'search'].some((name) => filters[name]);

  return (
    <>
      <PageHeader
        title={staff ? 'Assets' : 'My devices'}
        description={staff ? 'Hardware inventory with network addresses.' : 'Equipment assigned to you.'}
        actions={staff && <ButtonLink to="/assets/new" icon="plus">New asset</ButtonLink>}
      />

      <section className="rounded-xl border border-line bg-surface shadow-sm">
        <div className="flex flex-wrap items-center gap-2 border-b border-line p-3">
          <form
            className="relative min-w-[220px] flex-1"
            onSubmit={(event) => { event.preventDefault(); setFilter('search', searchText.trim()); }}
            role="search"
          >
            <Icon name="search" className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-muted" />
            <Input
              type="search"
              placeholder="Tag, name, serial, IP, MAC or hostname, press Enter"
              aria-label="Search assets"
              className="pl-9"
              value={searchText}
              onChange={(event) => setSearchText(event.target.value)}
            />
          </form>
          <Select aria-label="Type" className="w-auto" value={filters.type ?? ''} onChange={(e) => setFilter('type', e.target.value)}>
            <option value="">All types</option>
            {ASSET_TYPES.map((type) => <option key={type} value={type}>{label(type)}</option>)}
          </Select>
          <Select aria-label="Status" className="w-auto" value={filters.status ?? ''} onChange={(e) => setFilter('status', e.target.value)}>
            <option value="">All statuses</option>
            {ASSET_STATUSES.map((status) => <option key={status} value={status}>{label(status)}</option>)}
          </Select>
          {hasFilters && (
            <button
              type="button"
              className="px-2 text-sm font-medium text-primary hover:underline"
              onClick={() => { setSearchText(''); setSearchParams({}); }}
            >
              Clear filters
            </button>
          )}
        </div>

        {assets.error && <ErrorState error={assets.error} onRetry={assets.reload} />}
        {!assets.error && assets.loading && !assets.data && <LoadingState label="Loading assets…" />}
        {assets.data && assets.data.content.length === 0 && (
          <EmptyState
            icon="asset"
            title={hasFilters ? 'No matching assets' : 'No assets'}
            message={hasFilters ? 'Try a different search or filter.' : staff ? 'Register the first device.' : 'No equipment is assigned to you.'}
          />
        )}
        {assets.data && assets.data.content.length > 0 && (
          <>
            <div className={`${t.wrapper} ${assets.loading ? 'opacity-60' : ''}`}>
              <table className={t.table}>
                <thead className={t.head}>
                  <tr>
                    <th className={t.th}>Asset tag</th>
                    <th className={t.th}>Name</th>
                    <th className={t.th}>Type</th>
                    <th className={t.th}>Status</th>
                    <th className={t.th}>Assigned to</th>
                    <th className={t.th}>IP addresses</th>
                    <th className={t.th}>Warranty</th>
                  </tr>
                </thead>
                <tbody>
                  {assets.data.content.map((asset) => {
                    const ips = asset.networkInterfaces.map((nic) => nic.ipAddress).filter(Boolean);
                    return (
                      <tr key={asset.id} className={t.row}>
                        <td className={t.td}>
                          <Link to={`/assets/${asset.id}`} className="font-mono text-xs font-medium text-primary hover:underline">{asset.assetTag}</Link>
                        </td>
                        <td className={t.td}>
                          <span className="text-ink">{asset.name}</span>
                          {asset.location && <p className="text-xs text-muted">{asset.location}</p>}
                        </td>
                        <td className={t.td}>{label(asset.assetType)}</td>
                        <td className={t.td}><AssetStatusBadge status={asset.status} /></td>
                        <td className={t.td}>{asset.assignedUser?.fullName ?? <span className="text-muted">—</span>}</td>
                        <td className={`${t.td} font-mono text-xs`}>{ips.length ? ips.join(', ') : <span className="font-sans text-muted">—</span>}</td>
                        <td className={`${t.td} whitespace-nowrap`}><WarrantyDate value={asset.warrantyExpiresOn} /></td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            <Pagination {...assets.data} size={PAGE_SIZE} onChange={(next) => setFilter('page', String(next))} />
          </>
        )}
      </section>
    </>
  );
}
