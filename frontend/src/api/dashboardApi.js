import { apiRequest } from './client.js';

/** @param {number|undefined} days 7, 30 or 90; undefined for all time */
export function fetchDashboard(days, signal) {
  return apiRequest('/api/dashboard', { params: { days }, signal });
}
