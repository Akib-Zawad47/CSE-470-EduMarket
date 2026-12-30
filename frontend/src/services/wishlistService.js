import { request } from './apiClient';

export const BUILDER_ALLOWED_ROLES = ['INSTRUCTOR', 'ADMIN'];

export function isBuilderAllowedRole(role) {
  return BUILDER_ALLOWED_ROLES.includes(String(role || '').trim().toUpperCase());
}

export async function fetchAllCourses() {
  return request('/api/student-portal/courses');
}

export async function fetchStudentEnrollments(allCourses = []) {
  try {
    const profile = await request('/api/v1/checkout/me');
    if (!profile || !Array.isArray(profile.enrolledCourseIds)) return { profile, enrolled: [] };
    const courseMap = {};
    for (const c of allCourses) {
      courseMap[c.courseId] = c;
    }
    const enrolled = profile.enrolledCourseIds
      .map((cid, idx) =>
        courseMap[cid]
          ? { ...courseMap[cid], status: 'ACTIVE', progress: idx % 2 === 0 ? 72 : 45 }
          : null
      )
      .filter(Boolean);
    return { profile, enrolled };
  } catch {
    return { profile: null, enrolled: [] };
  }
}

export async function fetchWishlist(studentId) {
  return request(`/api/wishlist/${encodeURIComponent(studentId)}`);
}

export async function addCourseToWishlist(studentId, course) {
  const courseId = typeof course === 'object' ? course.courseId : course;
  return request(
    `/api/wishlist/${encodeURIComponent(studentId)}/${encodeURIComponent(courseId)}`,
    { method: 'POST' }
  );
}

export async function removeCourseFromWishlist(studentId, courseId) {
  return request(
    `/api/wishlist/${encodeURIComponent(studentId)}/${encodeURIComponent(courseId)}`,
    { method: 'DELETE' }
  );
}
