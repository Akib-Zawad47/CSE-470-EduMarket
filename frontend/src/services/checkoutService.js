import { API_BASE_URL, downloadFile, request } from './apiClient';

export const API_ORIGIN = API_BASE_URL;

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

export const fetchCatalog = () => request('/api/v1/checkout/catalog');

export const fetchActivePromotions = () => request('/api/v1/checkout/promotions');

export const fetchMyStudentProfile = () => request('/api/v1/checkout/me');

export const fetchStudents = () => request('/api/v1/checkout/students');

export const previewCart = (payload) =>
  request('/api/v1/checkout/preview', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const fetchGatewayStatus = ({ provider } = {}) =>
  request(`/api/v1/checkout/gateway/status${buildQuery(provider ? { provider } : {})}`);

export const createPaymentIntent = (payload) =>
  request('/api/v1/checkout/gateway/intent', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const processCheckout = (payload) =>
  request('/api/v1/checkout/process', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const verifySslCommerzPayment = (payload) =>
  request('/api/v1/checkout/sslcommerz/verify', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const fetchPayments = (studentId) =>
  request(`/api/v1/checkout/payments${buildQuery(studentId ? { studentId } : {})}`);

export const trackFunnelEvent = async (userId, courseId, eventType) => {
  try {
    await request('/api/v1/checkout/funnel-event', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ userId, courseId, eventType }),
    });
  } catch (err) {
    console.warn('Funnel event tracking skipped:', err?.message);
  }
};

export const fetchInvoices = (studentId) =>
  request(`/api/v1/invoices${buildQuery(studentId ? { studentId } : {})}`);

export const downloadInvoicePdf = (invoiceId, invoiceNumber) => {
  const safeName = invoiceNumber
    ? `${String(invoiceNumber).replace(/[^A-Za-z0-9._-]/g, '_')}.pdf`
    : `invoice_${invoiceId}.pdf`;
  return downloadFile(`/api/v1/invoices/${encodeURIComponent(invoiceId)}/pdf`, safeName);
};

export const downloadBatchReceiptPdf = (invoiceIds) =>
  downloadFile(
    `/api/v1/invoices/batch/pdf?ids=${invoiceIds.map((id) => encodeURIComponent(id)).join(',')}`,
    'EduMarket_Receipt.pdf'
  );
