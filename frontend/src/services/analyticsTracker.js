import { request } from './apiClient';

export const trackFunnelEvent = async (courseId, eventType) => {
  if (!courseId) return;
  try {
    await request('/api/v1/analytics/events', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        courseId,
        eventType, // 'PAGE_VIEW' | 'ADD_TO_CART' | 'CHECKOUT_START' | 'PURCHASE' | 'ABANDON'
      }),
    });
  } catch (err) {
    console.warn('Analytics event skipped:', err.message);
  }
};
