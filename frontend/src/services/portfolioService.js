const DEFAULT_API = typeof window !== "undefined" && window.location.hostname !== "localhost"
  ? "https://cse-470-edumarket.onrender.com"
  : "http://localhost:8080";
const BASE_URL = (import.meta.env.VITE_API_URL || DEFAULT_API).replace(/\/$/, "");
const API_BASE = `${BASE_URL}/api/public/instructors`;

async function requestJson(url, options = {}) {
  const response = await fetch(url, options);
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    const message = (data && (data.message || data.error)) || `Request failed with status ${response.status}`;
    const error = new Error(message);
    error.status = response.status;
    error.response = { status: response.status, data };
    throw error;
  }
  return data;
}

export async function fetchInstructors(search = "") {
  const params = new URLSearchParams({ search });
  return requestJson(`${API_BASE}?${params}`);
}

export async function fetchPortfolio(instructorId) {
  return requestJson(`${API_BASE}/${encodeURIComponent(instructorId)}`);
}

export async function updateInstructorProfile(instructorId, data) {
  return requestJson(`${API_BASE}/${encodeURIComponent(instructorId)}`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(data),
  });
}
