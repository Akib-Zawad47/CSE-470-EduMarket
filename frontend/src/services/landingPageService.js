import { request } from './apiClient';

export async function fetchPages() {
  return request('/api/landing-pages');
}

export async function fetchPage(id) {
  return request(`/api/landing-pages/${encodeURIComponent(id)}`);
}

export async function createPage(page) {
  return request('/api/landing-pages', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(page),
  });
}

export async function updatePage(id, page) {
  return request(`/api/landing-pages/${encodeURIComponent(id)}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(page),
  });
}

export async function deletePage(id) {
  await request(`/api/landing-pages/${encodeURIComponent(id)}`, {
    method: 'DELETE',
  });
}

export async function fetchPublicPage(slug) {
  return request(`/api/public/landing-pages/${encodeURIComponent(slug)}`);
}

/** Turns a fetch/API error into a short sentence the user can read. */
export function errorMessage(error, fallback) {
  const data = error && error.response && error.response.data;
  return (data && (data.message || data.error)) || (error && error.message) || fallback;
}
