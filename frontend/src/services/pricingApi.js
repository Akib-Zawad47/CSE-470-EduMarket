import { request } from './apiClient';

export const getCourses = () => request('/api/courses');

export const previewPrice = (studentId, courseIds, couponCode) => {
  const params = new URLSearchParams();
  params.set('studentId', studentId);
  params.set('courseIds', courseIds.join(','));
  if (couponCode && couponCode.trim()) {
    params.set('couponCode', couponCode.trim());
  }
  return request(`/api/cart/price-preview?${params.toString()}`);
};
