// Shared HTTP client for the TechDesk API.
//
// Session contract (see docs/architecture.md):
// - the browser keeps the HttpOnly JSESSIONID cookie automatically;
// - Spring Security puts a CSRF token in the readable XSRF-TOKEN cookie, and every
//   POST/PUT/DELETE must send it back in the X-XSRF-TOKEN header.

const CSRF_COOKIE = 'XSRF-TOKEN';
const CSRF_HEADER = 'X-XSRF-TOKEN';

/** Fired on `window` after every successful POST/PUT/DELETE (see useApi refreshOnMutation). */
export const MUTATION_EVENT = 'techdesk:mutation';

/** Error thrown for every non-2xx response. `fieldErrors` holds validation messages per field. */
export class ApiError extends Error {
  constructor(status, message, fieldErrors = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

let unauthorizedHandler = null;

/** Registers a callback for expired sessions (HTTP 401 outside the /api/auth endpoints). */
export function onUnauthorized(handler) {
  unauthorizedHandler = handler;
}

function readCookie(name) {
  const entry = document.cookie.split('; ').find((cookie) => cookie.startsWith(`${name}=`));
  return entry ? decodeURIComponent(entry.slice(name.length + 1)) : null;
}

/** Asks the backend for a (new) CSRF cookie. Called at start-up and after login/logout. */
export async function refreshCsrfToken() {
  await fetch('/api/auth/csrf', { credentials: 'same-origin' });
  return readCookie(CSRF_COOKIE);
}

function toQueryString(params) {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      query.append(key, value);
    }
  });
  const text = query.toString();
  return text ? `?${text}` : '';
}

const DEFAULT_MESSAGES = {
  401: 'Your session has expired. Please sign in again.',
  403: 'You do not have permission to perform this action.',
  404: 'The requested item was not found.',
  500: 'The server reported an unexpected error.',
};

async function send(url, method, body, signal) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (method !== 'GET') {
    headers[CSRF_HEADER] = readCookie(CSRF_COOKIE) ?? (await refreshCsrfToken());
  }
  return fetch(url, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
    signal,
    credentials: 'same-origin',
  });
}

/**
 * Sends a request and returns the parsed JSON body (or null for 204 No Content).
 *
 * @param {string} path      API path, e.g. "/api/tickets"
 * @param {object} [options] method, body (JSON), params (query string), signal (AbortSignal)
 */
export async function apiRequest(path, { method = 'GET', body, params, signal } = {}) {
  const url = path + (params ? toQueryString(params) : '');
  let response = await send(url, method, body, signal);

  // A missing or outdated CSRF token is rejected with 403 before the request is processed,
  // so it is safe to fetch a fresh token and try exactly once more.
  if (response.status === 403 && method !== 'GET') {
    await refreshCsrfToken();
    response = await send(url, method, body, signal);
  }

  if (response.ok && method !== 'GET') {
    // Lets auto-refreshing lists and counters update right after a successful change.
    window.dispatchEvent(new Event(MUTATION_EVENT));
  }
  if (response.status === 204) {
    return null;
  }

  const data = await response.json().catch(() => null);
  if (!response.ok) {
    if (response.status === 401 && !path.startsWith('/api/auth/') && unauthorizedHandler) {
      unauthorizedHandler();
    }
    const message = data?.detail ?? DEFAULT_MESSAGES[response.status] ?? `Request failed (HTTP ${response.status})`;
    throw new ApiError(response.status, message, data?.errors ?? {});
  }
  return data;
}
