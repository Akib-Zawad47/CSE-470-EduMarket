import React, { useEffect, useState } from 'react';
import {
  BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid, Legend
} from 'recharts';
import { API_BASE_URL, request } from '../services/apiClient';

export default function AdCampaignSection() {
  const [campaigns, setCampaigns] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    request('/api/v1/analytics/campaigns')
      .then((data) => {
        if (active) setCampaigns(data || []);
      })
      .catch((err) => {
        console.error('Failed to load campaign metrics:', err);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  const handleExportCsv = (campaignId) => {
    window.open(`${API_BASE_URL}/api/v1/reports/campaign/${campaignId}/export`, '_blank');
  };

  const totalSpend = campaigns.reduce((sum, c) => sum + Number(c.totalSpend || 0), 0);
  const totalRevenue = campaigns.reduce((sum, c) => sum + Number(c.totalRevenue || 0), 0);
  const overallRoi = totalSpend > 0 ? (((totalRevenue - totalSpend) / totalSpend) * 100).toFixed(2) : '0.00';

  return (
    <section style={{ background: '#fff', border: '1px solid #e5e7eb', borderRadius: '10px', padding: '20px', marginTop: '28px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px', marginBottom: '16px' }}>
        <div>
          <h2 style={{ margin: 0 }}>Ad Campaign Tracking & Audit Reports</h2>
          <p style={{ margin: '4px 0 0', color: '#6b7280', fontSize: '14px' }}>
            Multi-channel ad spend, CTR, ROI diagnostics, and exportable compliance audit logs
          </p>
        </div>

        {/* Summary Badges */}
        <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
          <div style={{ background: '#f9fafb', border: '1px solid #e5e7eb', borderRadius: '8px', padding: '8px 14px' }}>
            <div style={{ fontSize: '11px', color: '#6b7280', textTransform: 'uppercase' }}>Total Ad Spend</div>
            <div style={{ fontWeight: 700, fontSize: '16px' }}>${totalSpend.toFixed(2)}</div>
          </div>
          <div style={{ background: '#f9fafb', border: '1px solid #e5e7eb', borderRadius: '8px', padding: '8px 14px' }}>
            <div style={{ fontSize: '11px', color: '#6b7280', textTransform: 'uppercase' }}>Attributed Revenue</div>
            <div style={{ fontWeight: 700, fontSize: '16px', color: '#059669' }}>${totalRevenue.toFixed(2)}</div>
          </div>
          <div style={{ background: '#ecfdf5', border: '1px solid #a7f3d0', borderRadius: '8px', padding: '8px 14px' }}>
            <div style={{ fontSize: '11px', color: '#065f46', textTransform: 'uppercase' }}>Portfolio ROI</div>
            <div style={{ fontWeight: 700, fontSize: '16px', color: '#059669' }}>{overallRoi}%</div>
          </div>
        </div>
      </div>

      {loading ? (
        <p>Loading campaign metrics...</p>
      ) : campaigns.length === 0 ? (
        <p style={{ color: '#6b7280' }}>No marketing campaigns found.</p>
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
                <Bar dataKey="totalSpend" name="Ad Spend ($)" fill="#f59e0b" radius={[4, 4, 0, 0]} />
                <Bar dataKey="totalRevenue" name="Revenue ($)" fill="#10b981" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>

          {/* Campaign Performance & CSV Export Table */}
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '14px' }}>
              <thead>
                <tr style={{ borderBottom: '2px solid #e5e7eb', color: '#374151' }}>
                  <th style={{ padding: '10px' }}>Campaign</th>
                  <th style={{ padding: '10px' }}>Impressions</th>
                  <th style={{ padding: '10px' }}>Clicks</th>
                  <th style={{ padding: '10px' }}>CTR</th>
                  <th style={{ padding: '10px' }}>Conversions</th>
                  <th style={{ padding: '10px' }}>Spend</th>
                  <th style={{ padding: '10px' }}>Revenue</th>
                  <th style={{ padding: '10px' }}>ROI</th>
                  <th style={{ padding: '10px' }}>Audit Report</th>
                </tr>
              </thead>
              <tbody>
                {campaigns.map((c) => (
                  <tr key={c.campaignId} style={{ borderBottom: '1px solid #f3f4f6' }}>
                    <td style={{ padding: '10px', fontWeight: 600 }}>{c.campaignName}</td>
                    <td style={{ padding: '10px' }}>{Number(c.impressions || 0).toLocaleString()}</td>
                    <td style={{ padding: '10px' }}>{Number(c.clicks || 0).toLocaleString()}</td>
                    <td style={{ padding: '10px' }}>{Number(c.ctrPercent || 0).toFixed(2)}%</td>
                    <td style={{ padding: '10px' }}>{c.conversions}</td>
                    <td style={{ padding: '10px' }}>${Number(c.totalSpend || 0).toFixed(2)}</td>
                    <td style={{ padding: '10px', color: '#059669', fontWeight: 600 }}>${Number(c.totalRevenue || 0).toFixed(2)}</td>
                    <td style={{ padding: '10px' }}>
                      <span style={{
                        background: Number(c.roiPercent) >= 0 ? '#dcfce7' : '#fee2e2',
                        color: Number(c.roiPercent) >= 0 ? '#166534' : '#991b1b',
                        padding: '3px 8px',
                        borderRadius: '999px',
                        fontWeight: 600,
                        fontSize: '12px'
                      }}>
                        {Number(c.roiPercent || 0).toFixed(2)}%
                      </span>
                    </td>
                    <td style={{ padding: '10px' }}>
                      <button
                        type="button"
                        onClick={() => handleExportCsv(c.campaignId)}
                        style={{
                          padding: '6px 10px',
                          fontSize: '12px',
                          borderRadius: '6px',
                          border: '1px solid #d1d5db',
                          background: '#f9fafb',
                          cursor: 'pointer',
                          fontWeight: 600
                        }}
                      >
                        Export CSV
                      </button>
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
