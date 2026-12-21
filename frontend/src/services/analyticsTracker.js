import axios from 'axios';

export const trackFunnelEvent = async (courseId, eventType) => {
  if (!courseId) return;
  try {
    await axios.post('http://localhost:8080/api/v1/analytics/events', {
      courseId,
      eventType // 'PAGE_VIEW' | 'ADD_TO_CART' | 'CHECKOUT_START' | 'PURCHASE' | 'ABANDON'
    });
  } catch (err) {
    console.warn('Analytics event skipped:', err.message);
  }
};