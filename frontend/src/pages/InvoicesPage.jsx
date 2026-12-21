import React, { useEffect, useState } from 'react';
import {
  fetchInvoices,
  fetchPayments,
  fetchStudents,
  getInvoicePdfUrl,
  getBatchReceiptPdfUrl
} from '../services/checkoutService';
import '../styles/checkout.css';

const STATUS_CLASS = {
  PAID: 'pill-green',
  ACTIVE: 'pill-green',
  FAILED: 'pill-red',
  PENDING: 'pill-amber',
  REFUNDED: 'pill-slate'
};

export default function InvoicesPage() {
  const [students, setStudents] = useState([]);
  const [filterStudentId, setFilterStudentId] = useState('');
  const [invoices, setInvoices] = useState([]);
  const [payments, setPayments] = useState([]);
  const [activeTab, setActiveTab] = useState('invoices');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadData = async (studentIdValue) => {
    setLoading(true);
    setError('');
    try {
      const sid = studentIdValue ? Number(studentIdValue) : undefined;
      const [invRes, payRes, stuRes] = await Promise.all([
        fetchInvoices(sid),
        fetchPayments(sid),
        students.length === 0 ? fetchStudents() : Promise.resolve(students)
      ]);
      setInvoices(invRes);
      setPayments(payRes);
      if (students.length === 0) {
        setStudents(stuRes);
      }
    } catch (err) {
      setError('Failed to load invoices and payment history from backend.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData(filterStudentId);
  }, [filterStudentId]);

  const totalRevenue = invoices.reduce((sum, inv) => sum + Number(inv.totalAmount || 0), 0);

  return (
    <div className="checkout-page">
      <div className="checkout-header">
        <div>
          <h1>Invoices &amp; Payment History</h1>
          <p>Review generated PDF invoices, promotion attributions, and payment gateway transaction logs.</p>
        </div>
        <div style={{ display: 'flex', gap: '10px', alignItems: 'center', flexWrap: 'wrap' }}>
          <select
            className="form-input"
            style={{ width: 'auto', minWidth: '220px' }}
            value={filterStudentId}
            onChange={(e) => setFilterStudentId(e.target.value)}
          >
            <option value="">All Students</option>
            {students.map((s) => (
              <option key={s.userId} value={s.userId}>
                #{s.userId} — {s.name}
              </option>
            ))}
          </select>

          {invoices.length > 1 && (
            <a
              className="btn btn-primary"
              href={getBatchReceiptPdfUrl(invoices.slice(0, 14).map((i) => i.invoiceId))}
              target="_blank"
              rel="noreferrer"
            >
              Export Combined PDF ({Math.min(invoices.length, 14)})
            </a>
          )}
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      <div className="student-bar" style={{ marginBottom: '18px' }}>
        <div style={{ display: 'flex', gap: '8px' }}>
          <button
            type="button"
            className={`btn ${activeTab === 'invoices' ? 'btn-primary' : 'btn-outline'}`}
            onClick={() => setActiveTab('invoices')}
          >
            PDF Invoices ({invoices.length})
          </button>
          <button
            type="button"
            className={`btn ${activeTab === 'payments' ? 'btn-primary' : 'btn-outline'}`}
            onClick={() => setActiveTab('payments')}
          >
            Payment Transactions ({payments.length})
          </button>
        </div>

        <div className="student-pills">
          <span className="pill pill-green">Invoiced Revenue: ${totalRevenue.toFixed(2)}</span>
        </div>
      </div>

      <div className="panel-card" style={{ overflowX: 'auto' }}>
        {loading ? (
          <p style={{ color: '#64748b' }}>Loading records...</p>
        ) : activeTab === 'invoices' ? (
          invoices.length === 0 ? (
            <p style={{ color: '#64748b' }}>No invoices found for the selected filter.</p>
          ) : (
            <table className="data-table">
              <thead>
                <tr>
                  <th>Invoice #</th>
                  <th>Student</th>
                  <th>Course</th>
                  <th>Promo / Coupon</th>
                  <th>Method</th>
                  <th>Total Paid</th>
                  <th>Issue Date</th>
                  <th>PDF</th>
                </tr>
              </thead>
              <tbody>
                {invoices.map((inv) => (
                  <tr key={inv.invoiceId}>
                    <td style={{ fontWeight: 700 }}>{inv.invoiceNumber}</td>
                    <td>
                      <div>{inv.studentName}</div>
                      <div style={{ fontSize: '11px', color: '#64748b' }}>{inv.studentEmail}</div>
                    </td>
                    <td>{inv.courseTitle}</td>
                    <td>
                      {inv.couponCode ? (
                        <span className="pill pill-amber">
                          {inv.couponCode} (-${Number(inv.discountAmount).toFixed(2)})
                        </span>
                      ) : Number(inv.discountAmount) > 0 ? (
                        <span className="pill pill-green">Points (-${Number(inv.discountAmount).toFixed(2)})</span>
                      ) : (
                        <span style={{ color: '#94a3b8' }}>—</span>
                      )}
                    </td>
                    <td>{inv.paymentMethod}</td>
                    <td style={{ fontWeight: 700 }}>${Number(inv.totalAmount).toFixed(2)}</td>
                    <td>{inv.issueDate}</td>
                    <td>
                      <a
                        className="btn btn-outline"
                        href={getInvoicePdfUrl(inv.invoiceId)}
                        target="_blank"
                        rel="noreferrer"
                      >
                        Download PDF
                      </a>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )
        ) : payments.length === 0 ? (
          <p style={{ color: '#64748b' }}>No payment transactions found.</p>
        ) : (
          <table className="data-table">
            <thead>
              <tr>
                <th>Payment ID</th>
                <th>Student</th>
                <th>Course</th>
                <th>Method</th>
                <th>Amount</th>
                <th>Status</th>
                <th>Invoice</th>
                <th>Timestamp</th>
              </tr>
            </thead>
            <tbody>
              {payments.map((p) => (
                <tr key={p.paymentId}>
                  <td>#{p.paymentId}</td>
                  <td>{p.studentName}</td>
                  <td>{p.courseTitle}</td>
                  <td>{p.paymentMethod}</td>
                  <td style={{ fontWeight: 700 }}>${Number(p.amount).toFixed(2)}</td>
                  <td>
                    <span className={`pill ${STATUS_CLASS[p.paymentStatus] || 'pill-slate'}`}>
                      {p.paymentStatus}
                    </span>
                  </td>
                  <td>
                    {p.invoiceId ? (
                      <a
                        href={getInvoicePdfUrl(p.invoiceId)}
                        target="_blank"
                        rel="noreferrer"
                        style={{ color: '#1d4ed8', fontWeight: 600 }}
                      >
                        {p.invoiceNumber}
                      </a>
                    ) : (
                      <span style={{ color: '#94a3b8' }}>—</span>
                    )}
                  </td>
                  <td>{p.transactionDate ? String(p.transactionDate).replace('T', ' ').slice(0, 16) : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
