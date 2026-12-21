import { API_BASE_URL } from './apiClient';

const API = `${API_BASE_URL}/api`;

async function requestJson(url, options = {}) {
  const response = await fetch(url, options);
  if (response.status === 204) {
    return null;
  }
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    const message = (data && (data.message || data.error)) || `Request failed (${response.status})`;
    const error = new Error(message);
    error.status = response.status;
    error.response = { status: response.status, data };
    throw error;
  }
  return data;
}

export async function fetchPages() {
  return requestJson(`${API}/landing-pages`);
}

export async function fetchPage(id) {
  return requestJson(`${API}/landing-pages/${encodeURIComponent(id)}`);
}

export async function createPage(page) {
  return requestJson(`${API}/landing-pages`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(page),
  });
}

export async function updatePage(id, page) {
  return requestJson(`${API}/landing-pages/${encodeURIComponent(id)}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(page),
  });
}

export async function deletePage(id) {
  await requestJson(`${API}/landing-pages/${encodeURIComponent(id)}`, {
    method: 'DELETE',
  });
}

export async function fetchPublicPage(slug) {
  return requestJson(`${API}/public/landing-pages/${encodeURIComponent(slug)}`);
}

/** Turns a fetch/API error into a short sentence the user can read. */
export function errorMessage(error, fallback) {
  const data = error && error.response && error.response.data;
  return (data && (data.message || data.error)) || (error && error.message) || fallback;
}
