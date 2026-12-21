import { API_BASE_URL } from './apiClient';

export const API_ORIGIN = API_BASE_URL;
const CHECKOUT_BASE = `${API_ORIGIN}/api/v1/checkout`;
const INVOICES_BASE = `${API_ORIGIN}/api/v1/invoices`;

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

function buildQuery(params = {}) {
  const qs = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') {
      qs.set(k, String(v));
    }
  });
  const str = qs.toString();
  return str ? `?${str}` : '';
}

export const fetchCatalog = () => requestJson(`${CHECKOUT_BASE}/catalog`);

export const fetchActivePromotions = () => requestJson(`${CHECKOUT_BASE}/promotions`);

export const fetchStudents = () => requestJson(`${CHECKOUT_BASE}/students`);

export const previewCart = (payload) =>
  requestJson(`${CHECKOUT_BASE}/preview`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const fetchGatewayStatus = (params = {}) =>
  requestJson(`${CHECKOUT_BASE}/gateway/status${buildQuery(params)}`);

export const createPaymentIntent = (payload) =>
  requestJson(`${CHECKOUT_BASE}/gateway/intent`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const processCheckout = (payload) =>
  requestJson(`${CHECKOUT_BASE}/process`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const fetchPayments = (studentId) =>
  requestJson(`${CHECKOUT_BASE}/payments${buildQuery(studentId ? { studentId } : {})}`);

export const trackFunnelEvent = async (userId, courseId, eventType) => {
  try {
    await requestJson(`${CHECKOUT_BASE}/funnel-event`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ userId, courseId, eventType }),
    });
  } catch (err) {
    console.warn('Funnel event tracking skipped:', err?.message);
  }
};

export const fetchInvoices = (studentId) =>
  requestJson(`${INVOICES_BASE}${buildQuery(studentId ? { studentId } : {})}`);

export const getInvoicePdfUrl = (invoiceId) => `${INVOICES_BASE}/${invoiceId}/pdf`;

export const getBatchReceiptPdfUrl = (invoiceIds) =>
  `${INVOICES_BASE}/batch/pdf?ids=${invoiceIds.join(',')}`;
