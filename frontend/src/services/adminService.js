import { request } from './apiClient';

function buildQuery(params = {}) {
  const qs = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '' && v !== 'ALL') {
      qs.set(k, String(v));
    }
  });
  const str = qs.toString();
  return str ? `?${str}` : '';
}

function postAction(path, reason) {
  return request(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ reason: reason || '' }),
  });
}

export const fetchAdminDashboard = () => request('/api/admin/dashboard');

export const fetchAdminUsers = (params = {}) =>
  request(`/api/admin/users${buildQuery(params)}`);

export const fetchAdminUserDetail = (userId) =>
  request(`/api/admin/users/${encodeURIComponent(userId)}`);

export const approveUser = (userId, reason) =>
  postAction(`/api/admin/users/${encodeURIComponent(userId)}/approve`, reason);

export const rejectUser = (userId, reason) =>
  postAction(`/api/admin/users/${encodeURIComponent(userId)}/reject`, reason);

export const suspendUser = (userId, reason) =>
  postAction(`/api/admin/users/${encodeURIComponent(userId)}/suspend`, reason);

export const deactivateUser = (userId, reason) =>
  postAction(`/api/admin/users/${encodeURIComponent(userId)}/deactivate`, reason);

export const restoreUser = (userId, reason) =>
  postAction(`/api/admin/users/${encodeURIComponent(userId)}/restore`, reason);

export const removeUserSafely = (userId, reason) =>
  request(
    `/api/admin/users/${encodeURIComponent(userId)}${buildQuery({ reason })}`,
    { method: 'DELETE' }
  );

export const fetchAdminCourses = (params = {}) =>
  request(`/api/admin/courses${buildQuery(params)}`);

export const approveCourse = (courseId, reason) =>
  postAction(`/api/admin/courses/${encodeURIComponent(courseId)}/approve`, reason);

export const rejectCourse = (courseId, reason) =>
  postAction(`/api/admin/courses/${encodeURIComponent(courseId)}/reject`, reason);

export const fetchAdminCourseRevisions = (status) =>
  request(`/api/admin/course-revisions${buildQuery({ status })}`);

export const approveCourseRevision = (revisionId, reason) =>
  postAction(`/api/admin/course-revisions/${encodeURIComponent(revisionId)}/approve`, reason);

export const rejectCourseRevision = (revisionId, reason) =>
  postAction(`/api/admin/course-revisions/${encodeURIComponent(revisionId)}/reject`, reason);

export const fetchAdminEnrollments = (status) =>
  request(`/api/admin/enrollments${buildQuery({ status })}`);

export const fetchAdminPayments = (status) =>
  request(`/api/admin/payments${buildQuery({ status })}`);

export const refundAdminPayment = (paymentId, reason) =>
  postAction(`/api/admin/payments/${encodeURIComponent(paymentId)}/refund`, reason);

export const fetchAdminRefunds = () => request('/api/admin/refunds');

export const fetchAdminAuditLogs = (params = {}) =>
  request(`/api/admin/audit-logs${buildQuery(params)}`);
