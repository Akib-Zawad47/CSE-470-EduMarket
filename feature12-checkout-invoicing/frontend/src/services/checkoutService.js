import axios from 'axios';

export const API_ORIGIN = import.meta.env.VITE_API_URL || 'http://localhost:8080';
const CHECKOUT_BASE = `${API_ORIGIN}/api/v1/checkout`;
const INVOICES_BASE = `${API_ORIGIN}/api/v1/invoices`;

export const fetchCatalog = async () => {
  const res = await axios.get(`${CHECKOUT_BASE}/catalog`);
  return res.data;
};

export const fetchActivePromotions = async () => {
  const res = await axios.get(`${CHECKOUT_BASE}/promotions`);
  return res.data;
};

export const fetchStudents = async () => {
  const res = await axios.get(`${CHECKOUT_BASE}/students`);
  return res.data;
};

export const previewCart = async (payload) => {
  const res = await axios.post(`${CHECKOUT_BASE}/preview`, payload);
  return res.data;
};

export const fetchGatewayStatus = async (params = {}) => {
  const res = await axios.get(`${CHECKOUT_BASE}/gateway/status`, { params });
  return res.data;
};

export const createPaymentIntent = async (payload) => {
  const res = await axios.post(`${CHECKOUT_BASE}/gateway/intent`, payload);
  return res.data;
};

export const processCheckout = async (payload) => {
  const res = await axios.post(`${CHECKOUT_BASE}/process`, payload);
  return res.data;
};

export const fetchPayments = async (studentId) => {
  const params = studentId ? { studentId } : {};
  const res = await axios.get(`${CHECKOUT_BASE}/payments`, { params });
  return res.data;
};

export const trackFunnelEvent = async (userId, courseId, eventType) => {
  try {
    await axios.post(`${CHECKOUT_BASE}/funnel-event`, { userId, courseId, eventType });
  } catch (err) {
    console.warn('Funnel event tracking skipped:', err?.message);
  }
};

export const fetchInvoices = async (studentId) => {
  const params = studentId ? { studentId } : {};
  const res = await axios.get(INVOICES_BASE, { params });
  return res.data;
};

export const getInvoicePdfUrl = (invoiceId) => `${INVOICES_BASE}/${invoiceId}/pdf`;

export const getBatchReceiptPdfUrl = (invoiceIds) =>
  `${INVOICES_BASE}/batch/pdf?ids=${invoiceIds.join(',')}`;
