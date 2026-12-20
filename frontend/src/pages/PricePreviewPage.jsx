import React, { useEffect, useState } from 'react';
import { getCourses, previewPrice } from '../services/pricingApi';
import '../styles/shoilyFeatures.css';

const money = (value) => `৳${Number(value).toFixed(2)}`;

export default function PricePreviewPage() {
  const [courses, setCourses] = useState([]);
  const [selectedIds, setSelectedIds] = useState([]);
  const [studentId, setStudentId] = useState(4);
  const [couponCode, setCouponCode] = useState('');
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    getCourses()
      .then(setCourses)
      .catch((err) => setError(err.message));
  }, []);

  const toggleCourse = (courseId) => {
    setSelectedIds((current) =>
      current.includes(courseId)
        ? current.filter((id) => id !== courseId)
        : [...current, courseId]
    );
  };

  const handleCalculate = async (event) => {
    event.preventDefault();
    if (selectedIds.length === 0) {
      setError('Select at least one course');
      return;
    }
    try {
      setLoading(true);
      setError('');
      const data = await previewPrice(studentId, selectedIds, couponCode);
      setResult(data);
    } catch (err) {
      setResult(null);
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="shoily-page">
      <div className="shoily-container">
        <div className="shoily-header">
          <div>
            <h1 className="shoily-title">Course Price Preview</h1>
            <p className="shoily-subtitle">
              Feature 10 — See how early-bird, coupon, time-limited and bundle promotions change the price.
            </p>
          </div>
        </div>

        {error && <div className="shoily-alert-error">{error}</div>}

        <div className="shoily-card">
          <h2 className="shoily-card-title">Your cart</h2>
          <form onSubmit={handleCalculate}>
            <div className="shoily-form-row">
              <input
                className="shoily-input"
                type="number"
                min="1"
                value={studentId}
                onChange={(e) => setStudentId(e.target.value)}
                placeholder="Student ID"
              />
              <input
                className="shoily-input"
                type="text"
                value={couponCode}
                onChange={(e) => setCouponCode(e.target.value)}
                placeholder="Coupon code (optional)"
              />
              <button className="shoily-btn" type="submit" disabled={loading}>
                {loading ? 'Calculating...' : 'Calculate price'}
              </button>
            </div>

            <div style={{ marginTop: 16 }}>
              {courses.map((course) => (
                <label key={course.courseId} style={{ display: 'block', marginBottom: 8 }}>
                  <input
                    type="checkbox"
                    checked={selectedIds.includes(course.courseId)}
                    onChange={() => toggleCourse(course.courseId)}
                  />{' '}
                  {course.title} — {money(course.price)}
                </label>
              ))}
              {courses.length === 0 && !error && (
                <p className="shoily-subtitle">No courses found.</p>
              )}
            </div>
          </form>
        </div>

        {result && (
          <>
            <div className="shoily-kpi-grid">
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">Subtotal</div>
                <div className="shoily-kpi-value">{money(result.subtotal)}</div>
                <div className="shoily-kpi-sub">Before discounts</div>
              </div>
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">Total Discount</div>
                <div className="shoily-kpi-value">{money(result.totalDiscount)}</div>
                <div className="shoily-kpi-sub">Best promotion per course</div>
              </div>
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">You Pay</div>
                <div className="shoily-kpi-value">{money(result.total)}</div>
                <div className="shoily-kpi-sub">After discounts</div>
              </div>
            </div>

            <div className="shoily-card">
              <h2 className="shoily-card-title">Price per course</h2>
              <div className="shoily-table-wrap">
                <table className="shoily-table">
                  <thead>
                    <tr>
                      <th>Course</th>
                      <th>Original</th>
                      <th>Promotion</th>
                      <th>Discount</th>
                      <th>You pay</th>
                    </tr>
                  </thead>
                  <tbody>
                    {result.lines.map((line) => (
                      <tr key={line.courseId}>
                        <td>{line.title}</td>
                        <td>{money(line.originalPrice)}</td>
                        <td>
                          {line.promotionId
                            ? `${line.couponCode} (${line.promotionType})`
                            : 'None'}
                        </td>
                        <td>{money(line.discountAmount)}</td>
                        <td>{money(line.finalPrice)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
