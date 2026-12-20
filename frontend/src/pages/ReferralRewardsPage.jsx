import React, { useCallback, useEffect, useState } from 'react';
import {
  applyCode,
  completeReferral,
  generateCode,
  getBalance,
  getMyReferrals,
  redeemPoints,
} from '../services/referralApi';
import '../styles/shoilyFeatures.css';

const STATUS_BADGE = {
  PENDING: 'badge-pending',
  SUCCESSFUL: 'badge-approved',
  EXPIRED: 'badge-suspended',
};

export default function ReferralRewardsPage() {
  const [studentId, setStudentId] = useState(4);
  const [inputStudentId, setInputStudentId] = useState(4);
  const [balance, setBalance] = useState(null);
  const [referrals, setReferrals] = useState([]);
  const [codeToApply, setCodeToApply] = useState('');
  const [points, setPoints] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const loadData = useCallback(async () => {
    try {
      const [balanceData, referralData] = await Promise.all([
        getBalance(studentId),
        getMyReferrals(studentId),
      ]);
      setBalance(balanceData.rewardPoints);
      setReferrals(referralData);
    } catch (err) {
      setBalance(null);
      setReferrals([]);
      setError(err.message);
    }
  }, [studentId]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  // Runs one action, shows a message, reloads the data. Returns true if it worked.
  const run = async (action, buildNotice) => {
    try {
      setError('');
      setNotice('');
      const data = await action();
      setNotice(buildNotice(data));
      await loadData();
      return true;
    } catch (err) {
      setError(err.message);
      return false;
    }
  };

  const handleLoadStudent = (event) => {
    event.preventDefault();
    setError('');
    setNotice('');
    setStudentId(Number(inputStudentId));
  };

  const handleGenerate = () =>
    run(() => generateCode(studentId), (data) => `Your invite code is ${data.referralCode}`);

  const handleApply = async (event) => {
    event.preventDefault();
    if (!codeToApply.trim()) {
      setError('Enter a referral code');
      return;
    }
    const ok = await run(
      () => applyCode(codeToApply, studentId),
      () => 'Referral code applied. The reward is paid after your first purchase.'
    );
    if (ok) setCodeToApply('');
  };

  const handleRedeem = async (event) => {
    event.preventDefault();
    const amount = Number(points);
    if (!Number.isInteger(amount) || amount <= 0) {
      setError('Enter a whole number of points above 0');
      return;
    }
    const ok = await run(
      () => redeemPoints(studentId, amount),
      (data) => `Redeemed ${amount} points. New balance: ${data.rewardPoints}`
    );
    if (ok) setPoints('');
  };

  // Demo helper: checkout (Feature 12) will call this automatically after a payment is PAID.
  const handleComplete = () =>
    run(
      () => completeReferral(studentId),
      (data) =>
        data.message
          ? data.message
          : `Referral completed. ${data.rewardAmount} points were added to the inviter.`
    );

  return (
    <div className="shoily-page">
      <div className="shoily-container">
        <div className="shoily-header">
          <div>
            <h1 className="shoily-title">Student Referrals &amp; Rewards</h1>
            <p className="shoily-subtitle">
              Feature 15 — Share an invite code, earn points when a friend makes their first purchase, and spend your points.
            </p>
          </div>
        </div>

        {error && <div className="shoily-alert-error">{error}</div>}
        {notice && <div className="shoily-alert-success">{notice}</div>}

        <div className="shoily-card">
          <h2 className="shoily-card-title">Student</h2>
          <form onSubmit={handleLoadStudent} className="shoily-form-row">
            <input
              className="shoily-input"
              type="number"
              min="1"
              value={inputStudentId}
              onChange={(e) => setInputStudentId(e.target.value)}
              placeholder="Student ID"
            />
            <button className="shoily-btn" type="submit">Load student</button>
          </form>
        </div>

        <div className="shoily-kpi-grid">
          <div className="shoily-kpi-card">
            <div className="shoily-kpi-label">Reward Points</div>
            <div className="shoily-kpi-value">{balance ?? '-'}</div>
            <div className="shoily-kpi-sub">Student #{studentId}</div>
          </div>
          <div className="shoily-kpi-card">
            <div className="shoily-kpi-label">Invite Codes</div>
            <div className="shoily-kpi-value">{referrals.length}</div>
            <div className="shoily-kpi-sub">Created by this student</div>
          </div>
        </div>

        <div className="shoily-card">
          <h2 className="shoily-card-title">My invite codes</h2>
          <button className="shoily-btn" onClick={handleGenerate}>Get my invite code</button>
          <div className="shoily-table-wrap" style={{ marginTop: 16 }}>
            <table className="shoily-table">
              <thead>
                <tr>
                  <th>Code</th>
                  <th>Status</th>
                  <th>Used by student</th>
                  <th>Reward</th>
                  <th>Date</th>
                </tr>
              </thead>
              <tbody>
                {referrals.map((r) => (
                  <tr key={r.referralId}>
                    <td>{r.referralCode}</td>
                    <td>
                      <span className={`shoily-badge ${STATUS_BADGE[r.status] || ''}`}>{r.status}</span>
                    </td>
                    <td>{r.referredId ?? 'Not used yet'}</td>
                    <td>{r.rewardAmount}</td>
                    <td>{r.referralDate}</td>
                  </tr>
                ))}
                {referrals.length === 0 && (
                  <tr>
                    <td colSpan="5">No invite codes yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </div>

        <div className="shoily-card">
          <h2 className="shoily-card-title">Use a friend's code</h2>
          <form onSubmit={handleApply} className="shoily-form-row">
            <input
              className="shoily-input"
              type="text"
              value={codeToApply}
              onChange={(e) => setCodeToApply(e.target.value)}
              placeholder="Referral code"
            />
            <button className="shoily-btn" type="submit">Apply code</button>
          </form>
        </div>

        <div className="shoily-card">
          <h2 className="shoily-card-title">Spend points</h2>
          <form onSubmit={handleRedeem} className="shoily-form-row">
            <input
              className="shoily-input"
              type="number"
              min="1"
              value={points}
              onChange={(e) => setPoints(e.target.value)}
              placeholder="Points to spend"
            />
            <button className="shoily-btn" type="submit">Redeem</button>
          </form>
        </div>

        <div className="shoily-card">
          <h2 className="shoily-card-title">Demo: complete this student's referral</h2>
          <p className="shoily-subtitle">
            For a student who used a code and has a paid purchase. Checkout will do this automatically later.
          </p>
          <button className="shoily-btn shoily-btn-secondary" onClick={handleComplete}>
            Complete referral
          </button>
        </div>
      </div>
    </div>
  );
}
