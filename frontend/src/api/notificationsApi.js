import { apiRequest } from './client.js';

/** E-mail history (administrators only). @param {object} params status, page, size, sort */
export function fetchNotifications(params, signal) {
  return apiRequest('/api/notifications', { params, signal });
}

/** Delivery switch, SMTP host, sender and allowlist; never credentials. */
export function fetchNotificationSettings(signal) {
  return apiRequest('/api/notifications/settings', { signal });
}

export function sendTestEmail(recipient) {
  return apiRequest('/api/notifications/test', { method: 'POST', body: { recipient } });
}
