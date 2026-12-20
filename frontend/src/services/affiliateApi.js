import { request } from './apiClient';

export const getAffiliates = () => request('/api/affiliates');

export const getAffiliateDashboard = (affiliateId) =>
  request(`/api/affiliates/${affiliateId}/dashboard`);

export const trackAffiliateClick = (referralCode, courseId, source) =>
  request(
    `/api/affiliates/track-click?referralCode=${encodeURIComponent(referralCode)}&courseId=${courseId}&source=${encodeURIComponent(source)}`,
    { method: 'POST' }
  );

export const updateAffiliateStatus = (affiliateId, status) =>
  request(`/api/affiliates/${affiliateId}/status?status=${encodeURIComponent(status)}`, {
    method: 'PATCH',
  });
