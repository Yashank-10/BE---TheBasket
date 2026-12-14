export class ApiError extends Error {
  constructor(message, status, code) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
  }
}

export async function apiRequest(path, { customerId, ...options } = {}) {
  const headers = new Headers(options.headers || {});
  if (customerId) headers.set('X-Customer-Id', customerId);
  if (options.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  let response;
  try {
    response = await fetch(path, { ...options, headers });
  } catch {
    throw new ApiError('Could not reach the backend. Check that the required services are running.', 0);
  }

  const raw = await response.text();
  let body = null;
  if (raw) {
    try {
      body = JSON.parse(raw);
    } catch {
      body = null;
    }
  }

  if (!response.ok) {
    const message = body?.message || body?.detail || raw || `Request failed (${response.status})`;
    throw new ApiError(message, response.status, body?.code);
  }

  if (raw && !body) {
    throw new ApiError('The backend returned an unreadable response.', response.status);
  }
  return body;
}

export const skuPattern = /^[A-Z0-9-]{1,50}$/;
export const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function formatDate(value) {
  if (!value) return '—';
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(date);
}
