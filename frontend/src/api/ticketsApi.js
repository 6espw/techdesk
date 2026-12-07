import { apiRequest } from './client.js';

/** @param {object} params status, priority, categoryId, assigneeId, unassigned, assetId, search, page, size, sort */
export function fetchTickets(params, signal) {
  return apiRequest('/api/tickets', { params, signal });
}

export function fetchTicket(id, signal) {
  return apiRequest(`/api/tickets/${id}`, { signal });
}

export function createTicket(ticket) {
  return apiRequest('/api/tickets', { method: 'POST', body: ticket });
}

export function updateTicket(id, ticket) {
  return apiRequest(`/api/tickets/${id}`, { method: 'PUT', body: ticket });
}

export function changeTicketStatus(id, status) {
  return apiRequest(`/api/tickets/${id}/status`, { method: 'PUT', body: { status } });
}

/** @param {number|null} assigneeId null removes the assignee */
export function assignTicket(id, assigneeId) {
  return apiRequest(`/api/tickets/${id}/assignee`, { method: 'PUT', body: { assigneeId } });
}

export function deleteTicket(id) {
  return apiRequest(`/api/tickets/${id}`, { method: 'DELETE' });
}

export function fetchComments(ticketId, signal) {
  return apiRequest(`/api/tickets/${ticketId}/comments`, { signal });
}

export function addComment(ticketId, comment) {
  return apiRequest(`/api/tickets/${ticketId}/comments`, { method: 'POST', body: comment });
}

export function fetchActivities(ticketId, signal) {
  return apiRequest(`/api/tickets/${ticketId}/activities`, { signal });
}
