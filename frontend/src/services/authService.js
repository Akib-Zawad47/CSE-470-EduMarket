import { request } from "./apiClient";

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

export function getDefaultRouteForRole(role) {
  switch (String(role || "").toUpperCase()) {
    case "ADMIN":
      return "/admin";
    case "INSTRUCTOR":
      return "/analytics";
    case "AFFILIATE":
      return "/affiliates";
    case "STUDENT":
      return "/student-portal";
    default:
      return "/";
  }
}

export function registerUser(payload) {
  return request("/api/auth/register", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
}

export function loginUser(payload) {
  return request("/api/auth/login", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
}

export function adminLoginUser(payload) {
  return request("/api/auth/admin/login", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
}

export function logoutUser(token) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  return request("/api/auth/logout", {
    method: "POST",
    headers,
  });
}

export function fetchCurrentUser(token) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  return request("/api/auth/me", { headers });
}

export function fetchRoleWorkspace(roleSegment, ownerUserId, token) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  return request(`/api/workspaces/${roleSegment}/${ownerUserId}/overview`, { headers });
}
