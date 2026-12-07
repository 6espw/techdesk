// Enum values, labels and formatting helpers shared by all pages.

export const TICKET_STATUSES = ['OPEN', 'IN_PROGRESS', 'ON_HOLD', 'RESOLVED', 'CLOSED'];
export const TICKET_PRIORITIES = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];
export const ASSET_TYPES = ['LAPTOP', 'DESKTOP', 'SERVER', 'PRINTER', 'SWITCH', 'ROUTER', 'FIREWALL',
  'ACCESS_POINT', 'PHONE', 'MONITOR', 'OTHER'];
export const ASSET_STATUSES = ['IN_STOCK', 'IN_USE', 'IN_REPAIR', 'RETIRED'];
export const ROLES = ['ADMIN', 'TECHNICIAN', 'USER'];
export const IP_ASSIGNMENTS = ['DHCP', 'STATIC'];

/** Mirrors TicketStatus.canChangeTo in the backend (the backend still enforces it). */
export const STATUS_TRANSITIONS = {
  OPEN: ['IN_PROGRESS', 'ON_HOLD', 'RESOLVED', 'CLOSED'],
  IN_PROGRESS: ['OPEN', 'ON_HOLD', 'RESOLVED'],
  ON_HOLD: ['OPEN', 'IN_PROGRESS', 'RESOLVED'],
  RESOLVED: ['IN_PROGRESS', 'CLOSED'],
  CLOSED: [],
};

const SPECIAL_LABELS = { ADMIN: 'Administrator', DHCP: 'DHCP', STATIC: 'Static' };

/** "IN_PROGRESS" -> "In progress" */
export function label(value) {
  if (!value) {
    return '—';
  }
  if (SPECIAL_LABELS[value]) {
    return SPECIAL_LABELS[value];
  }
  const text = value.replaceAll('_', ' ').toLowerCase();
  return text.charAt(0).toUpperCase() + text.slice(1);
}

export function isStaff(user) {
  return user?.role === 'ADMIN' || user?.role === 'TECHNICIAN';
}

const dateFormat = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' });
const dateTimeFormat = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' });

/** "2026-12-17" is a calendar date: parse it as local time, not UTC. */
function parseLocalDate(value) {
  const [year, month, day] = value.split('-').map(Number);
  return new Date(year, month - 1, day);
}

export function formatDate(value) {
  return value ? dateFormat.format(parseLocalDate(value)) : '—';
}

export function formatDateTime(value) {
  return value ? dateTimeFormat.format(new Date(value)) : '—';
}

/** Whole days from today until a calendar date (negative when in the past). */
export function daysUntil(value) {
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  return Math.round((parseLocalDate(value) - today) / 86_400_000);
}

export function formatHours(hours) {
  if (hours === null || hours === undefined) {
    return '—';
  }
  return hours < 48 ? `${hours.toFixed(1)} h` : `${(hours / 24).toFixed(1)} days`;
}

/** Converts blank form values to null before they are sent to the API. */
export function blankToNull(value) {
  return value === '' || value === undefined ? null : value;
}

/** Select boxes return strings; the API expects numeric IDs (or null). */
export function toId(value) {
  return value === '' || value === null || value === undefined ? null : Number(value);
}

const relativeFormat = new Intl.RelativeTimeFormat('en', { numeric: 'auto' });

/** "5 minutes ago", "yesterday", … (falls back to the date after a week). */
export function formatRelative(value) {
  if (!value) {
    return '—';
  }
  const seconds = Math.round((new Date(value) - Date.now()) / 1000);
  const abs = Math.abs(seconds);
  if (abs < 60) return 'just now';
  if (abs < 3600) return relativeFormat.format(Math.round(seconds / 60), 'minute');
  if (abs < 86_400) return relativeFormat.format(Math.round(seconds / 3600), 'hour');
  if (abs < 604_800) return relativeFormat.format(Math.round(seconds / 86_400), 'day');
  return formatDateTime(value);
}
