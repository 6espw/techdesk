import { apiRequest } from './client.js';

/** @param {object} params search, role, active, page, size, sort (administrators only) */
export function fetchUsers(params, signal) {
  return apiRequest('/api/users', { params, signal });
}

/** Active technicians and administrators (for ticket assignment). */
export function fetchAssignableUsers(signal) {
  return apiRequest('/api/users/assignable', { signal });
}

export function createUser(user) {
  return apiRequest('/api/users', { method: 'POST', body: user });
}

export function updateUser(id, user) {
  return apiRequest(`/api/users/${id}`, { method: 'PUT', body: user });
}

/** 409 Conflict if the user is linked to tickets, comments, history or assets (deactivate instead). */
export function deleteUser(id) {
  return apiRequest(`/api/users/${id}`, { method: 'DELETE' });
}

export function resetPassword(id, password) {
  return apiRequest(`/api/users/${id}/password`, { method: 'PUT', body: { password } });
}
