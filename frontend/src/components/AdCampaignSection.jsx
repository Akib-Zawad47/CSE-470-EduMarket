import React, { useEffect, useState } from 'react';
import {
  BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid, Legend
} from 'recharts';
import { request, downloadFile } from '../services/apiClient';
const CAMPAIGNS_PATH = '/api/v1/analytics/campaigns';

const OBJECTIVES = ['CONVERSIONS', 'TRAFFIC', 'BRAND_AWARENESS', 'ENGAGEMENT'];

const EMPTY_METRICS = {
  campaignId: '',
  impressions: '',
  clicks: '',
  conversions: '',
  adSpend: '',
  revenue: ''
};

export default function AdCampaignSection({
  campaigns = [],
  loading = false,
  onCampaignsChange
}) {
  const [campaignName, setCampaignName] = useState('');
  const [objective, setObjective] = useState('CONVERSIONS');
  const [budget, setBudget] = useState('');
  const [campaignMsg, setCampaignMsg] = useState({ type: '', text: '' });
  const [creatingCampaign, setCreatingCampaign] = useState(false);

  const [metricsForm, setMetricsForm] = useState(EMPTY_METRICS);
  const [metricsMsg, setMetricsMsg] = useState({ type: '', text: '' });
  const [loggingMetrics, setLoggingMetrics] = useState(false);

  const [deletingId, setDeletingId] = useState(null);

  useEffect(() => {
    if (campaigns.length > 0 && !metricsForm.campaignId) {
      setMetricsForm((prev) => ({
        ...prev,
        campaignId: String(campaigns[0].campaignId)
      }));
    }
  }, [campaigns, metricsForm.campaignId]);

  const handleExportCsv = async (campaignId) => {
    try {
      await downloadFile(
        `/api/v1/reports/campaign/${campaignId}/export`,
        `campaign_${campaignId}_audit.csv`
      );
    } catch (err) {
      setCampaignMsg({ type: 'error', text: err.message || 'CSV export failed.' });
    }
  };

  const handleExportPdf = async (campaignId) => {
    try {
      await downloadFile(
        `/api/v1/reports/campaign/${campaignId}/export/pdf`,
        `campaign_${campaignId}_audit.pdf`
      );
    } catch (err) {
      setCampaignMsg({ type: 'error', text: err.message || 'PDF export failed.' });
    }
  };

  const handleCreateCampaign = async (e) => {
    e.preventDefault();
    setCampaignMsg({ type: '', text: '' });

    const parsedBudget = Number(budget);
    if (!campaignName.trim()) {
      setCampaignMsg({ type: 'error', text: 'Enter a campaign name.' });
      return;
    }
    if (!budget || Number.isNaN(parsedBudget) || parsedBudget <= 0) {
      setCampaignMsg({ type: 'error', text: 'Enter a valid budget greater than 0.' });
      return;
    }

    setCreatingCampaign(true);
    try {
      const updated = await request(CAMPAIGNS_PATH, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          campaignName: campaignName.trim(),
          objective,
          budget: parsedBudget
        })
      });
      if (onCampaignsChange) onCampaignsChange(updated);

      if (updated.length > 0) {
        const newestId = updated.reduce(
          (max, c) => Math.max(max, Number(c.campaignId)),
          0
        );
        setMetricsForm((prev) => ({ ...prev, campaignId: String(newestId) }));
      }

      setCampaignName('');
      setBudget('');
      setCampaignMsg({ type: 'success', text: 'Campaign created and logged to audit trail.' });
    } catch (err) {
      setCampaignMsg({
        type: 'error',
        text: err.message || 'Failed to create campaign.'
      });
    } finally {
      setCreatingCampaign(false);
    }
  };

  const handleLogMetrics = async (e) => {
    e.preventDefault();
    setMetricsMsg({ type: '', text: '' });

    const { campaignId, impressions, clicks, conversions, adSpend, revenue } = metricsForm;
    if (!campaignId) {
      setMetricsMsg({ type: 'error', text: 'Create or select a campaign first.' });
      return;
    }

    const imp = Number(impressions);
    const clk = Number(clicks);
    const conv = Number(conversions);
    const spend = Number(adSpend);
    const rev = Number(revenue);

    const anyEmpty = [impressions, clicks, conversions, adSpend, revenue].some((v) => v === '');
    const invalidInts = [imp, clk, conv].some((n) => !Number.isInteger(n) || n < 0);
    const invalidAmounts = [spend, rev].some((n) => Number.isNaN(n) || n < 0);

    if (anyEmpty || invalidInts || invalidAmounts) {
      setMetricsMsg({
        type: 'error',
        text: 'Enter non-negative whole numbers for counts and non-negative amounts for spend/revenue.'
      });
      return;
    }

    setLoggingMetrics(true);
    try {
      const updated = await request(`${CAMPAIGNS_PATH}/${campaignId}/metrics`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          impressions: imp,
          clicks: clk,
          conversions: conv,
          adSpend: spend,
          revenue: rev
        })
      });
      if (onCampaignsChange) onCampaignsChange(updated);

      setMetricsForm((prev) => ({ ...EMPTY_METRICS, campaignId: prev.campaignId }));
      setMetricsMsg({ type: 'success', text: 'Metrics recorded and added to audit trail.' });
    } catch (err) {
      setMetricsMsg({
        type: 'error',
        text: err.message || 'Failed to record ad metrics.'
      });
    } finally {
      setLoggingMetrics(false);
    }
  };

  const handleDeleteCampaign = async (campaignId, name) => {
    if (!window.confirm(`Delete campaign "${name}"? Its metrics and audit logs will be removed; linked social posts will be unlinked.`)) {
      return;
    }

    setCampaignMsg({ type: '', text: '' });
    setDeletingId(campaignId);
    try {
      const updated = await request(`${CAMPAIGNS_PATH}/${campaignId}`, {
        method: 'DELETE'
      });
      const nextCampaigns = Array.isArray(updated) ? updated : [];
      if (onCampaignsChange) onCampaignsChange(nextCampaigns);

      setMetricsForm((prev) => {
        if (prev.campaignId !== String(campaignId)) return prev;
        return {
          ...EMPTY_METRICS,
          campaignId: nextCampaigns.length > 0 ? String(nextCampaigns[0].campaignId) : ''
        };
      });
      setCampaignMsg({ type: 'success', text: `Deleted "${name}".` });
    } catch (err) {
      setCampaignMsg({
        type: 'error',
        text: err.message || 'Failed to delete campaign.'
      });
    } finally {
      setDeletingId(null);
    }
  };

  const totalSpend = campaigns.reduce((sum, c) => sum + Number(c.totalSpend || 0), 0);
  const totalRevenue = campaigns.reduce((sum, c) => sum + Number(c.totalRevenue || 0), 0);
  const overallRoi = totalSpend > 0 ? (((totalRevenue - totalSpend) / totalSpend) * 100).toFixed(2) : '0.00';

  const inputStyle = {
    width: '100%',
    padding: '7px 9px',
    borderRadius: '6px',
    border: '1px solid #d1d5db',
    fontSize: '13px',
    boxSizing: 'border-box'
  };

  const labelStyle = {
    display: 'block',
    fontSize: '12px',
    fontWeight: 600,
    color: '#374151',
    marginBottom: '4px'
  };

  return (
    <section style={{ background: '#fff', border: '1px solid #e2e8f0', borderRadius: '12px', padding: '20px', marginTop: '24px', boxShadow: '0 1px 2px rgba(15, 23, 42, 0.04)' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px', marginBottom: '16px' }}>
        <div>
          <h2 style={{ margin: 0 }}>Ad Campaign Tracking & Audit Reports</h2>
          <p style={{ margin: '4px 0 0', color: '#6b7280', fontSize: '14px' }}>
            Create campaigns, record ad spend & conversions, track ROI, and export compliance audit logs
          </p>
        </div>

        {/* Summary Badges */}
        <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
          <div style={{ background: '#f9fafb', border: '1px solid #e5e7eb', borderRadius: '8px', padding: '8px 14px' }}>
            <div style={{ fontSize: '11px', color: '#6b7280', textTransform: 'uppercase' }}>Total Ad Spend</div>
            <div style={{ fontWeight: 700, fontSize: '16px' }}>৳{totalSpend.toFixed(2)}</div>
          </div>
          <div style={{ background: '#f9fafb', border: '1px solid #e5e7eb', borderRadius: '8px', padding: '8px 14px' }}>
            <div style={{ fontSize: '11px', color: '#6b7280', textTransform: 'uppercase' }}>Attributed Revenue</div>
            <div style={{ fontWeight: 700, fontSize: '16px', color: '#059669' }}>৳{totalRevenue.toFixed(2)}</div>
          </div>
          <div style={{ background: '#ecfdf5', border: '1px solid #a7f3d0', borderRadius: '8px', padding: '8px 14px' }}>
            <div style={{ fontSize: '11px', color: '#065f46', textTransform: 'uppercase' }}>Portfolio ROI</div>
            <div style={{ fontWeight: 700, fontSize: '16px', color: '#059669' }}>{overallRoi}%</div>
          </div>
        </div>
      </div>

      {/* Live Management Forms */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: '16px', marginBottom: '24px' }}>
        {/* Create Campaign Form */}
        <form
          onSubmit={handleCreateCampaign}
          style={{ background: '#f9fafb', border: '1px solid #e5e7eb', borderRadius: '8px', padding: '14px' }}
        >
          <h3 style={{ margin: '0 0 10px', fontSize: '15px' }}>Create New Campaign</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px', marginBottom: '10px' }}>
            <div style={{ gridColumn: '1 / -1' }}>
              <label style={labelStyle}>Campaign Name</label>
              <input
                type="text"
                value={campaignName}
                onChange={(e) => setCampaignName(e.target.value)}
                placeholder="e.g., Winter Finals Flash Sale"
                style={inputStyle}
              />
            </div>
            <div>
              <label style={labelStyle}>Objective</label>
              <select
                value={objective}
                onChange={(e) => setObjective(e.target.value)}
                style={inputStyle}
              >
                {OBJECTIVES.map((obj) => (
                  <option key={obj} value={obj}>{obj}</option>
                ))}
              </select>
            </div>
            <div>
              <label style={labelStyle}>Budget (BDT)</label>
              <input
                type="number"
                step="0.01"
                min="0.01"
                value={budget}
                onChange={(e) => setBudget(e.target.value)}
                placeholder="500.00"
                style={inputStyle}
              />
            </div>
          </div>
          {campaignMsg.text && (
            <p style={{ margin: '0 0 8px', fontSize: '12px', color: campaignMsg.type === 'error' ? '#dc2626' : '#059669' }}>
              {campaignMsg.text}
            </p>
          )}
          <button
            type="submit"
            disabled={creatingCampaign}
            style={{
              padding: '7px 14px',
              background: '#15803d',
              color: '#fff',
              border: 'none',
              borderRadius: '6px',
              fontSize: '13px',
              fontWeight: 600,
              cursor: 'pointer'
            }}
          >
            {creatingCampaign ? 'Creating...' : 'Create Campaign'}
          </button>
        </form>

        {/* Log Ad Metrics Form */}
        <form
          onSubmit={handleLogMetrics}
          style={{ background: '#f9fafb', border: '1px solid #e5e7eb', borderRadius: '8px', padding: '14px' }}
        >
          <h3 style={{ margin: '0 0 10px', fontSize: '15px' }}>Log Ad Metrics</h3>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: '10px', marginBottom: '10px' }}>
            <div style={{ gridColumn: '1 / -1' }}>
              <label style={labelStyle}>Campaign</label>
              <select
                value={metricsForm.campaignId}
                onChange={(e) => setMetricsForm((prev) => ({ ...prev, campaignId: e.target.value }))}
                style={inputStyle}
              >
                {campaigns.length === 0 && <option value="">No campaigns available</option>}
                {campaigns.map((c) => (
                  <option key={c.campaignId} value={String(c.campaignId)}>
                    {c.campaignName} (#{c.campaignId})
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label style={labelStyle}>Impressions</label>
              <input
                type="number"
                min="0"
                step="1"
                value={metricsForm.impressions}
                onChange={(e) => setMetricsForm((prev) => ({ ...prev, impressions: e.target.value }))}
                placeholder="5000"
                style={inputStyle}
              />
            </div>
            <div>
              <label style={labelStyle}>Clicks</label>
              <input
                type="number"
                min="0"
                step="1"
                value={metricsForm.clicks}
                onChange={(e) => setMetricsForm((prev) => ({ ...prev, clicks: e.target.value }))}
                placeholder="250"
                style={inputStyle}
              />
            </div>
            <div>
              <label style={labelStyle}>Conversions</label>
              <input
                type="number"
                min="0"
                step="1"
                value={metricsForm.conversions}
                onChange={(e) => setMetricsForm((prev) => ({ ...prev, conversions: e.target.value }))}
                placeholder="15"
                style={inputStyle}
              />
            </div>
            <div>
              <label style={labelStyle}>Ad Spend (BDT)</label>
              <input
                type="number"
                min="0"
                step="0.01"
                value={metricsForm.adSpend}
                onChange={(e) => setMetricsForm((prev) => ({ ...prev, adSpend: e.target.value }))}
                placeholder="120.00"
                style={inputStyle}
              />
            </div>
            <div style={{ gridColumn: 'span 2' }}>
              <label style={labelStyle}>Attributed Revenue (BDT)</label>
              <input
                type="number"
                min="0"
                step="0.01"
                value={metricsForm.revenue}
                onChange={(e) => setMetricsForm((prev) => ({ ...prev, revenue: e.target.value }))}
                placeholder="749.85"
                style={inputStyle}
              />
            </div>
          </div>
          {metricsMsg.text && (
            <p style={{ margin: '0 0 8px', fontSize: '12px', color: metricsMsg.type === 'error' ? '#dc2626' : '#059669' }}>
              {metricsMsg.text}
            </p>
          )}
          <button
            type="submit"
            disabled={loggingMetrics || campaigns.length === 0}
            style={{
              padding: '7px 14px',
              background: '#059669',
              color: '#fff',
              border: 'none',
              borderRadius: '6px',
              fontSize: '13px',
              fontWeight: 600,
              cursor: campaigns.length === 0 ? 'not-allowed' : 'pointer',
              opacity: campaigns.length === 0 ? 0.6 : 1
            }}
          >
            {loggingMetrics ? 'Saving...' : 'Log Metrics'}
          </button>
        </form>
      </div>

      {loading ? (
        <p>Loading campaign metrics...</p>
      ) : campaigns.length === 0 ? (
        <p style={{ color: '#6b7280' }}>No marketing campaigns found. Create one above to get started.</p>
      ) : (
        <>
          {/* Spend vs Revenue Chart */}
          <div style={{ width: '100%', height: 260, marginBottom: '24px' }}>
            <ResponsiveContainer>
              <BarChart data={campaigns} margin={{ top: 10, right: 20, left: 0, bottom: 5 }}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} />
                <XAxis dataKey="campaignName" />
                <YAxis />
                <Tooltip />
                <Legend />
                <Bar dataKey="totalSpend" name="Ad Spend (BDT)" fill="#f59e0b" radius={[4, 4, 0, 0]} />
                <Bar dataKey="totalRevenue" name="Revenue (BDT)" fill="#10b981" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>

          {/* Campaign Performance & Export / Actions Table */}
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '14px' }}>
              <thead>
                <tr style={{ borderBottom: '2px solid #e5e7eb', color: '#374151' }}>
                  <th style={{ padding: '10px' }}>Campaign</th>
                  <th style={{ padding: '10px' }}>Budget</th>
                  <th style={{ padding: '10px' }}>Impressions</th>
                  <th style={{ padding: '10px' }}>Clicks</th>
                  <th style={{ padding: '10px' }}>CTR</th>
                  <th style={{ padding: '10px' }}>Conversions</th>
                  <th style={{ padding: '10px' }}>Spend</th>
                  <th style={{ padding: '10px' }}>Revenue</th>
                  <th style={{ padding: '10px' }}>ROI</th>
                  <th style={{ padding: '10px' }}>Audit Report & Actions</th>
                </tr>
              </thead>
              <tbody>
                {campaigns.map((c) => (
                  <tr key={c.campaignId} style={{ borderBottom: '1px solid #f3f4f6' }}>
                    <td style={{ padding: '10px', fontWeight: 600 }}>{c.campaignName}</td>
                    <td style={{ padding: '10px' }}>৳{Number(c.budget || 0).toFixed(2)}</td>
                    <td style={{ padding: '10px' }}>{Number(c.impressions || 0).toLocaleString()}</td>
                    <td style={{ padding: '10px' }}>{Number(c.clicks || 0).toLocaleString()}</td>
                    <td style={{ padding: '10px' }}>{Number(c.ctrPercent || 0).toFixed(2)}%</td>
                    <td style={{ padding: '10px' }}>{c.conversions}</td>
                    <td style={{ padding: '10px' }}>৳{Number(c.totalSpend || 0).toFixed(2)}</td>
                    <td style={{ padding: '10px' }}>৳{Number(c.totalRevenue || 0).toFixed(2)}</td>
                    <td style={{ padding: '10px' }}>
                      <span style={{
                        background: Number(c.roiPercent) >= 0 ? '#d1fae5' : '#fee2e2',
                        color: Number(c.roiPercent) >= 0 ? '#065f46' : '#991b1b',
                        padding: '3px 8px',
                        borderRadius: '999px',
                        fontWeight: 600
                      }}>
                        {Number(c.roiPercent || 0).toFixed(2)}%
                      </span>
                    </td>
                    <td style={{ padding: '10px', whiteSpace: 'nowrap' }}>
                      <div style={{ display: 'flex', gap: '6px' }}>
                        <button
                          onClick={() => handleExportCsv(c.campaignId)}
                          style={{
                            padding: '6px 10px',
                            background: '#0d261a',
                            color: '#fef08a',
                            border: 'none',
                            borderRadius: '6px',
                            cursor: 'pointer',
                            fontSize: '12px',
                            fontWeight: 600
                          }}
                        >
                          Export CSV
                        </button>
                        <button
                          onClick={() => handleExportPdf(c.campaignId)}
                          style={{
                            padding: '6px 10px',
                            background: '#15803d',
                            color: '#fff',
                            border: 'none',
                            borderRadius: '6px',
                            cursor: 'pointer',
                            fontSize: '12px',
                            fontWeight: 600
                          }}
                        >
                          Export PDF
                        </button>
                        <button
                          onClick={() => handleDeleteCampaign(c.campaignId, c.campaignName)}
                          disabled={deletingId === c.campaignId}
                          style={{
                            padding: '6px 10px',
                            background: '#fee2e2',
                            color: '#991b1b',
                            border: 'none',
                            borderRadius: '6px',
                            cursor: deletingId === c.campaignId ? 'not-allowed' : 'pointer',
                            fontSize: '12px',
                            fontWeight: 600,
                            opacity: deletingId === c.campaignId ? 0.6 : 1
                          }}
                        >
                          {deletingId === c.campaignId ? 'Deleting...' : 'Delete'}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </section>
  );
}