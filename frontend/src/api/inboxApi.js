import { apiRequest } from './client.js';

/** The current user's in-app notifications. @param {object} params unread, page, size */
export function fetchInbox(params, signal) {
  return apiRequest('/api/inbox', { params, signal });
}

export function fetchUnreadCount(signal) {
  return apiRequest('/api/inbox/unread-count', { signal });
}

export function markNotificationRead(id) {
  return apiRequest(`/api/inbox/${id}/read`, { method: 'PUT' });
}

export function markAllNotificationsRead() {
  return apiRequest('/api/inbox/read-all', { method: 'PUT' });
}
