const DEFAULT_API = typeof window !== "undefined" && window.location.hostname !== "localhost"
  ? "https://cse-470-edumarket.onrender.com"
  : "http://localhost:8080";
const BASE_URL = (import.meta.env.VITE_API_URL || DEFAULT_API).replace(/\/$/, "");
const API_BASE = `${BASE_URL}/api/public/instructors`;

async function getJson(url) {
  const response = await fetch(url);
  if (!response.ok) {
    const error = new Error(`Request failed with status ${response.status}`);
    error.status = response.status;
    throw error;
  }
  return response.json();
}

export async function fetchInstructors(search = "") {
  const params = new URLSearchParams({ search });
  return getJson(`${API_BASE}?${params}`);
}

export async function fetchPortfolio(instructorId) {
  return getJson(`${API_BASE}/${encodeURIComponent(instructorId)}`);
}
