import { request } from "./apiClient";

export async function fetchInstructors(search = "") {
  const params = new URLSearchParams({ search });
  return request(`/api/public/instructors?${params}`);
}

export async function fetchPortfolio(instructorId) {
  return request(`/api/public/instructors/${encodeURIComponent(instructorId)}`);
}

export async function updateInstructorProfile(instructorId, data) {
  return request(`/api/public/instructors/${encodeURIComponent(instructorId)}`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(data),
  });
}
