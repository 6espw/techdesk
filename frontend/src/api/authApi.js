import { apiRequest } from './client.js';

export function fetchCurrentUser(signal) {
  return apiRequest('/api/auth/me', { signal });
}

export function login(email, password) {
  return apiRequest('/api/auth/login', { method: 'POST', body: { email, password } });
}

export function logout() {
  return apiRequest('/api/auth/logout', { method: 'POST' });
}
