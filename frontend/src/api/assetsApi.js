import { apiRequest } from './client.js';

/** @param {object} params type, status, assignedUserId, search, page, size, sort */
export function fetchAssets(params, signal) {
  return apiRequest('/api/assets', { params, signal });
}

export function fetchAsset(id, signal) {
  return apiRequest(`/api/assets/${id}`, { signal });
}

export function createAsset(asset) {
  return apiRequest('/api/assets', { method: 'POST', body: asset });
}

export function updateAsset(id, asset) {
  return apiRequest(`/api/assets/${id}`, { method: 'PUT', body: asset });
}

export function deleteAsset(id) {
  return apiRequest(`/api/assets/${id}`, { method: 'DELETE' });
}

export function addNetworkInterface(assetId, networkInterface) {
  return apiRequest(`/api/assets/${assetId}/interfaces`, { method: 'POST', body: networkInterface });
}

export function updateNetworkInterface(assetId, interfaceId, networkInterface) {
  return apiRequest(`/api/assets/${assetId}/interfaces/${interfaceId}`, { method: 'PUT', body: networkInterface });
}

export function deleteNetworkInterface(assetId, interfaceId) {
  return apiRequest(`/api/assets/${assetId}/interfaces/${interfaceId}`, { method: 'DELETE' });
}
