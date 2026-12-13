import React, { useEffect, useState } from 'react';

const API_BASE = 'http://localhost:8080/api/affiliates';

function statusBadge(status) {
  if (status === 'APPROVED') return 'badge-approved';
  if (status === 'SUSPENDED') return 'badge-suspended';
  return 'badge-pending';
}

export default function AffiliateTrackingPage() {
  const [affiliates, setAffiliates] = useState([]);
  const [courses, setCourses] = useState([]);
  const [selectedId, setSelectedId] = useState(null);
  const [dashboard, setDashboard] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  // Click simulation form
  const [referralCode, setReferralCode] = useState('');
  const [courseId, setCourseId] = useState('');
  const [source, setSource] = useState('facebook');

  const loadAffiliates = async () => {
    try {
      const [affRes, benchRes] = await Promise.all([
        fetch(API_BASE),
        fetch('http://localhost:8080/api/benchmarks'),
      ]);
      if (!affRes.ok) throw new Error('Failed to load affiliates');
      const affData = await affRes.json();
      setAffiliates(affData);

      if (benchRes.ok) {
        const courseData = await benchRes.json();
        setCourses(courseData);
        if (courseData.length > 0 && !courseId) {
          setCourseId(String(courseData[0].courseId));
        }
      }

      if (affData.length > 0 && selectedId == null) {
        setSelectedId(affData[0].userId);
        setReferralCode(affData[0].referralCode);
      }
      setError('');
    } catch (err) {
      setError(err.message);
    }
  };

  const loadDashboard = async (id) => {
    if (!id) return;
    try {
      const res = await fetch(`${API_BASE}/${id}/dashboard`);
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Failed to load affiliate dashboard');
      setDashboard(data);
    } catch (err) {
      setError(err.message);
    }
  };

  useEffect(() => {
    loadAffiliates();
  }, []);

  useEffect(() => {
    if (selectedId != null) {
      loadDashboard(selectedId);
    }
  }, [selectedId]);

  const handleTrackClick = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    try {
      const url = `${API_BASE}/track-click?referralCode=${encodeURIComponent(referralCode)}&courseId=${courseId}&source=${encodeURIComponent(source)}`;
      const res = await fetch(url, { method: 'POST' });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Could not record click');
      setNotice(`Recorded click #${data.clickId} for course #${data.courseId} from ${data.source}.`);
      loadAffiliates();
      loadDashboard(selectedId);
    } catch (err) {
      setError(err.message);
    }
  };

  const handleStatusChange = async (affiliateId, status) => {
    setError('');
    setNotice('');
    try {
      const res = await fetch(`${API_BASE}/${affiliateId}/status?status=${status}`, {
        method: 'PATCH',
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Could not update status');
      setNotice(`Affiliate ${data.name} is now ${data.status}.`);
      loadAffiliates();
      loadDashboard(selectedId);
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <div className="shoily-page">
      <div className="shoily-container">
        <div className="shoily-header">
          <div>
            <h1 className="shoily-title">Affiliate & Influencer Multi-Tier Tracking</h1>
            <p className="shoily-subtitle">
              Feature 16 — Track affiliate link clicks, enrollment attribution, and Tier-1 + Tier-2 commissions.
            </p>
          </div>
          <button className="shoily-btn shoily-btn-secondary" onClick={loadAffiliates}>
            Refresh
          </button>
        </div>

        {error && <div className="shoily-alert-error">{error}</div>}
        {notice && <div className="shoily-alert-success">{notice}</div>}

        <div className="shoily-card">
          <h2 className="shoily-card-title">All Affiliates & Multi-Tier Earnings</h2>
          <div className="shoily-table-wrap">
            <table className="shoily-table">
              <thead>
                <tr>
                  <th>Affiliate</th>
                  <th>Code</th>
                  <th>Status</th>
                  <th>Rate</th>
                  <th>Clicks</th>
                  <th>Paid Sales</th>
                  <th>Tier 1 Comm.</th>
                  <th>Tier 2 Comm.</th>
                  <th>Total Earned</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {affiliates.map((aff) => (
                  <tr
                    key={aff.userId}
                    style={{
                      background: aff.userId === selectedId ? '#eff6ff' : 'transparent',
                      cursor: 'pointer',
                    }}
                    onClick={() => {
                      setSelectedId(aff.userId);
                      setReferralCode(aff.referralCode);
                    }}
                  >
                    <td>
                      <strong>{aff.name}</strong>
                      {aff.parentAffiliateId && (
                        <div style={{ fontSize: 11, color: '#64748b' }}>
                          Upline ID: #{aff.parentAffiliateId}
                        </div>
                      )}
                    </td>
                    <td><code>{aff.referralCode}</code></td>
                    <td>
                      <span className={`shoily-badge ${statusBadge(aff.status)}`}>{aff.status}</span>
                    </td>
                    <td>{aff.commissionRate}%</td>
                    <td>{aff.totalClicks}</td>
                    <td>{aff.paidConversions}</td>
                    <td>৳{aff.tier1Commission}</td>
                    <td>৳{aff.tier2Commission}</td>
                    <td><strong>৳{aff.totalCommission}</strong></td>
                    <td onClick={(e) => e.stopPropagation()}>
                      {aff.status !== 'APPROVED' ? (
                        <button
                          className="shoily-btn"
                          style={{ padding: '5px 10px', fontSize: 12 }}
                          onClick={() => handleStatusChange(aff.userId, 'APPROVED')}
                        >
                          Approve
                        </button>
                      ) : (
                        <button
                          className="shoily-btn shoily-btn-danger"
                          onClick={() => handleStatusChange(aff.userId, 'SUSPENDED')}
                        >
                          Suspend
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        <div className="shoily-card">
          <h2 className="shoily-card-title">Simulate Affiliate Tracking Link Click</h2>
          <form onSubmit={handleTrackClick} className="shoily-form-row">
            <select
              className="shoily-select"
              value={referralCode}
              onChange={(e) => setReferralCode(e.target.value)}
            >
              {affiliates.map((a) => (
                <option key={a.userId} value={a.referralCode}>
                  {a.name} ({a.referralCode})
                </option>
              ))}
            </select>

            <select
              className="shoily-select"
              value={courseId}
              onChange={(e) => setCourseId(e.target.value)}
            >
              {courses.map((c) => (
                <option key={c.courseId} value={c.courseId}>
                  {c.courseTitle} (৳{c.eduMarketPrice})
                </option>
              ))}
            </select>

            <select
              className="shoily-select"
              value={source}
              onChange={(e) => setSource(e.target.value)}
            >
              <option value="facebook">Facebook</option>
              <option value="youtube">YouTube</option>
              <option value="instagram">Instagram</option>
              <option value="linkedin">LinkedIn</option>
            </select>

            <button type="submit" className="shoily-btn">
              Record Tracking Click
            </button>
          </form>
        </div>

        {dashboard && (
          <>
            <div className="shoily-kpi-grid">
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">Selected Partner</div>
                <div className="shoily-kpi-value">{dashboard.summary.name}</div>
                <div className="shoily-kpi-sub">
                  Code: {dashboard.summary.referralCode} ({dashboard.summary.status})
                </div>
              </div>
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">Tier-1 Commission</div>
                <div className="shoily-kpi-value">৳{dashboard.summary.tier1Commission}</div>
                <div className="shoily-kpi-sub">
                  {dashboard.summary.commissionRate}% on ৳{dashboard.summary.directRevenue} direct sales
                </div>
              </div>
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">Tier-2 Override</div>
                <div className="shoily-kpi-value">৳{dashboard.summary.tier2Commission}</div>
                <div className="shoily-kpi-sub">
                  {dashboard.tier2OverrideRatePercent}% override on {dashboard.downlineAffiliates.length} sub-affiliate(s)
                </div>
              </div>
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">Total Payout</div>
                <div className="shoily-kpi-value">৳{dashboard.summary.totalCommission}</div>
                <div className="shoily-kpi-sub">Tier 1 + Tier 2 combined</div>
              </div>
            </div>

            <div className="shoily-card">
              <h2 className="shoily-card-title">
                Recent Tracking Clicks for {dashboard.summary.name} ({dashboard.recentClicks.length})
              </h2>
              {dashboard.recentClicks.length === 0 ? (
                <p className="shoily-subtitle">No clicks recorded yet for this affiliate.</p>
              ) : (
                <div className="shoily-table-wrap">
                  <table className="shoily-table">
                    <thead>
                      <tr>
                        <th>Click ID</th>
                        <th>Course ID</th>
                        <th>Source</th>
                        <th>Attributed Enrollment</th>
                        <th>Clicked At</th>
                      </tr>
                    </thead>
                    <tbody>
                      {dashboard.recentClicks.map((click) => (
                        <tr key={click.clickId}>
                          <td>#{click.clickId}</td>
                          <td>Course #{click.courseId}</td>
                          <td>{click.source || 'direct'}</td>
                          <td>
                            {click.enrollmentId ? (
                              <span className="shoily-badge badge-approved">
                                Enrollment #{click.enrollmentId}
                              </span>
                            ) : (
                              <span className="shoily-badge badge-nodata">Click Only</span>
                            )}
                          </td>
                          <td>{click.clickedAt ? new Date(click.clickedAt).toLocaleString() : '-'}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </>
        )}
      </div>
    </div>
  );
}
