import { apiRequest } from './client.js';

/** Tickets, assets (incl. IP/MAC/hostname) and, for administrators, users. */
export function search(query, signal) {
  return apiRequest('/api/search', { params: { q: query }, signal });
}
