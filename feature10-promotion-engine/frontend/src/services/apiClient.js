export const API_BASE_URL = 'http://localhost:8080';

export async function request(path, options = {}) {
  const res = await fetch(`${API_BASE_URL}${path}`, options);
  let data = null;
  if (res.status !== 204) {
    data = await res.json().catch(() => null);
  }
  if (!res.ok) {
    throw new Error((data && data.error) || `Request failed (${res.status})`);
  }
  return data;
}
