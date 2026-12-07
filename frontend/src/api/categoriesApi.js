import { apiRequest } from './client.js';

export function fetchCategories(signal) {
  return apiRequest('/api/categories', { signal });
}
