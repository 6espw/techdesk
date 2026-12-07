import { label } from '../utils/format.js';

const TONES = {
  neutral: 'bg-slate-100 text-slate-700 ring-slate-500/20',
  blue: 'bg-corporate-soft text-corporate ring-corporate/30',
  violet: 'bg-violet-soft text-violet ring-violet/30',
  orange: 'bg-orange-soft text-orange ring-orange/30',
  critical: 'bg-crimson-solid text-white ring-crimson-solid',
  green: 'bg-success-soft text-success ring-success/30',
  red: 'bg-crimson-soft text-crimson ring-crimson/30',
};

const DOTS = {
  neutral: 'bg-slate-400',
  blue: 'bg-corporate',
  violet: 'bg-violet',
  orange: 'bg-orange',
  critical: 'bg-white',
  green: 'bg-success',
  red: 'bg-crimson',
};

export function Badge({ tone = 'neutral', dot = false, children }) {
  return (
    <span className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-md px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${TONES[tone]}`}>
      {dot && <span className={`h-1.5 w-1.5 rounded-full ${DOTS[tone]}`} aria-hidden="true" />}
      {children}
    </span>
  );
}

const TICKET_STATUS_TONES = { OPEN: 'blue', IN_PROGRESS: 'violet', ON_HOLD: 'orange', RESOLVED: 'green', CLOSED: 'neutral' };
const PRIORITY_TONES = { LOW: 'neutral', MEDIUM: 'blue', HIGH: 'orange', CRITICAL: 'critical' };
const ASSET_STATUS_TONES = { IN_USE: 'green', IN_STOCK: 'blue', IN_REPAIR: 'orange', RETIRED: 'neutral' };
const ROLE_TONES = { ADMIN: 'violet', TECHNICIAN: 'blue', USER: 'neutral' };

export function TicketStatusBadge({ status }) {
  return <Badge tone={TICKET_STATUS_TONES[status]} dot>{label(status)}</Badge>;
}

export function PriorityBadge({ priority }) {
  return <Badge tone={PRIORITY_TONES[priority]}>{label(priority)}</Badge>;
}

export function AssetStatusBadge({ status }) {
  return <Badge tone={ASSET_STATUS_TONES[status]} dot>{label(status)}</Badge>;
}

export function RoleBadge({ role }) {
  return <Badge tone={ROLE_TONES[role]}>{label(role)}</Badge>;
}

export const PRIORITY_TONE = PRIORITY_TONES;
export const TICKET_STATUS_TONE = TICKET_STATUS_TONES;
export const ASSET_STATUS_TONE = ASSET_STATUS_TONES;
