import { request } from './apiClient';

export const fetchPublicCourses = () => request('/api/courses');

export const fetchMyCourses = () => request('/api/courses/mine');

export const createCourse = (payload) =>
  request('/api/courses', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const updateCourse = (courseId, payload) =>
  request(`/api/courses/${encodeURIComponent(courseId)}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const submitCourse = (courseId, reason = '') =>
  request(`/api/courses/${encodeURIComponent(courseId)}/submit`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ reason }),
  });

export const archiveCourse = (courseId, reason = '') =>
  request(`/api/courses/${encodeURIComponent(courseId)}/archive`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ reason }),
  });

export const restoreCourse = (courseId, reason = '') =>
  request(`/api/courses/${encodeURIComponent(courseId)}/restore`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ reason }),
  });
