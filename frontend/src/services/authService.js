import { API_BASE_URL } from "./apiClient";

const API_BASE = `${API_BASE_URL}/api`;
const TOKEN_KEY = "edumarket_auth_token";

export function getStoredToken() {
  return localStorage.getItem(TOKEN_KEY) || "";
}

export function setStoredToken(token) {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_KEY);
  }
}

async function parseJson(res) {
  if (!res.ok) {
    let msg = `Request failed (${res.status})`;
    try {
      const body = await res.json();
      if (body.message || body.error) msg = body.message || body.error;
    } catch {
      // ignore non-JSON
    }
    throw new Error(msg);
  }
  return res.json();
}

export function registerUser(payload) {
  return fetch(`${API_BASE}/auth/register`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  }).then(parseJson);
}

export function loginUser(payload) {
  return fetch(`${API_BASE}/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  }).then(parseJson);
}

export function fetchCurrentUser(token) {
  return fetch(`${API_BASE}/auth/me`, {
    headers: { Authorization: `Bearer ${token}` },
  }).then(parseJson);
}

export function fetchRoleWorkspace(roleSegment, ownerUserId, token) {
  return fetch(`${API_BASE}/workspaces/${roleSegment}/${ownerUserId}/overview`, {
    headers: { Authorization: `Bearer ${token}` },
  }).then(parseJson);
}
