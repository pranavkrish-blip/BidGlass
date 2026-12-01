export const API_BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '');
export const apiUrl = (path) => `${API_BASE}${path}`;

export const CURRENCY = import.meta.env.VITE_CURRENCY || '₹';

export function formatMoney(value) {
  if (value === null || value === undefined || value === '') return `${CURRENCY}0.00`;
  const num = Number(value);
  if (Number.isNaN(num)) return `${CURRENCY}${value}`;
  return `${CURRENCY}${num.toLocaleString('en-IN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;
}

export function formatRupeesInText(text) {
  if (typeof text !== 'string' || !text) return text ?? '';
  const escapedCurrency = CURRENCY.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const pattern = new RegExp(`(?:${escapedCurrency}|₹)(\\d+(?:\\.\\d{1,2})?)(?![\\d,])`, 'g');
  return text.replace(pattern, (_match, rawAmount) => formatMoney(rawAmount));
}

export class ApiError extends Error {
  constructor(status, code, message, fieldErrors = []) {
    super(message);
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }
}

async function request(path, options = {}) {
  const isFormData = options.body instanceof FormData;
  const headers = isFormData
    ? { ...(options.headers || {}) }
    : { 'Content-Type': 'application/json', ...(options.headers || {}) };

  const res = await fetch(apiUrl(path), {
    ...options,
    credentials: 'include',
    headers,
  });

  const contentType = res.headers.get('content-type') || '';
  if (contentType.includes('text/csv')) {
    if (!res.ok) throw new ApiError(res.status, 'INTERNAL', 'Export failed.');
    return res.text();
  }

  let payload = null;
  if (contentType.includes('application/json')) {
    payload = await res.json();
  }

  if (!res.ok) {
    const code = payload?.code || 'INTERNAL';
    const message = payload?.message || `Request failed (${res.status})`;
    const fieldErrors = payload?.fieldErrors || [];
    throw new ApiError(res.status, code, message, fieldErrors);
  }

  return payload?.data !== undefined ? payload.data : payload;
}

export const api = {
  get: (path) => request(path, { method: 'GET' }),
  post: (path, body) =>
    request(path, {
      method: 'POST',
      body: body instanceof FormData ? body : JSON.stringify(body ?? {}),
    }),
  put: (path, body) =>
    request(path, {
      method: 'PUT',
      body: JSON.stringify(body ?? {}),
    }),
  del: (path) => request(path, { method: 'DELETE' }),
};
