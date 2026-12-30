const rawBase = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/+$/, '');
export const API_BASE_URL = rawBase.endsWith('/api') ? rawBase.slice(0, -4) : rawBase;
const TOKEN_KEY = 'edumarket_auth_token';

function buildHeaders(customHeaders) {
  const headers = new Headers(customHeaders || {});
  const token = localStorage.getItem(TOKEN_KEY) || '';
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  return headers;
}

export async function request(path, options = {}) {
  const headers = buildHeaders(options.headers);
  const res = await fetch(`${API_BASE_URL}${path}`, { ...options, headers });
  let data = null;
  if (res.status !== 204) {
    data = await res.json().catch(() => null);
  }
  if (!res.ok) {
    const message = (data && (data.error || data.message)) || `Request failed (${res.status})`;
    const error = new Error(message);
    error.status = res.status;
    error.response = { status: res.status, data };
    throw error;
  }
  return data;
}

export async function downloadFile(path, filename) {
  const headers = buildHeaders();
  const res = await fetch(`${API_BASE_URL}${path}`, { headers });
  if (!res.ok) {
    const data = await res.json().catch(() => null);
    const message = (data && (data.error || data.message)) || `Download failed (${res.status})`;
    const error = new Error(message);
    error.status = res.status;
    throw error;
  }
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}
