import { API_BASE_URL } from './apiClient';

const API = `${API_BASE_URL}/api`;
const STORAGE_KEY = 'edumarket_student_user';

export const BUILDER_ALLOWED_ROLES = ['INSTRUCTOR', 'AFFILIATE', 'ADMIN'];

export function isBuilderAllowedRole(role) {
  return BUILDER_ALLOWED_ROLES.includes(String(role || '').trim().toUpperCase());
}

export function getStoredUser() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

async function requestJson(url, options = {}) {
  const response = await fetch(url, options);
  if (response.status === 204) return null;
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

export async function loginStudent(email, password) {
  const user = await requestJson(`${API}/student-portal/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  localStorage.setItem(STORAGE_KEY, JSON.stringify(user));
  return user;
}

export async function loginBuilderUser(email, password) {
  const user = await loginStudent(email, password);
  if (!isBuilderAllowedRole(user?.role)) {
    throw new Error(
      `Access denied for role "${user?.role || 'STUDENT'}". Landing Page Builder is restricted to Instructors, Affiliates, and Admins.`
    );
  }
  return user;
}

export async function registerStudent({ name, email, password, major, level }) {
  const user = await requestJson(`${API}/student-portal/register`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name, email, password, major, level }),
  });
  localStorage.setItem(STORAGE_KEY, JSON.stringify(user));
  return user;
}

export async function fetchAllCourses() {
  return requestJson(`${API}/student-portal/courses`);
}

export async function fetchStudentEnrollments(studentId, allCourses = []) {
  try {
    const students = await requestJson(`${API}/v1/checkout/students`);
    const matched = (students || []).find((s) => Number(s.userId) === Number(studentId));
    if (!matched || !Array.isArray(matched.enrolledCourseIds)) return [];
    const courseMap = {};
    for (const c of allCourses) {
      courseMap[c.courseId] = c;
    }
    return matched.enrolledCourseIds
      .map((cid, idx) =>
        courseMap[cid]
          ? { ...courseMap[cid], status: 'ACTIVE', progress: idx % 2 === 0 ? 72 : 45 }
          : null
      )
      .filter(Boolean);
  } catch {
    return [];
  }
}

export async function fetchWishlist(studentId) {
  return requestJson(`${API}/wishlist/${encodeURIComponent(studentId)}`);
}

export async function addCourseToWishlist(studentId, course) {
  const courseId = typeof course === 'object' ? course.courseId : course;
  return requestJson(
    `${API}/wishlist/${encodeURIComponent(studentId)}/${encodeURIComponent(courseId)}`,
    { method: 'POST' }
  );
}

export async function removeCourseFromWishlist(studentId, courseId) {
  return requestJson(
    `${API}/wishlist/${encodeURIComponent(studentId)}/${encodeURIComponent(courseId)}`,
    { method: 'DELETE' }
  );
}
