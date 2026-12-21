import React, { useCallback, useEffect, useState } from 'react';
import {
  BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid, Cell
} from 'recharts';
import AdCampaignSection from '../components/AdCampaignSection';
import SocialAutoPosterSection from '../components/SocialAutoPosterSection';
import { request } from '../services/apiClient';

const STAGE_COLORS = {
  PAGE_VIEW: '#3b82f6',
  ADD_TO_CART: '#6366f1',
  CHECKOUT_START: '#f59e0b',
  PURCHASE: '#10b981',
  ABANDON: '#ef4444',
};

export default function AnalyticsDashboardPage() {
  const [trending, setTrending] = useState([]);
  const [courses, setCourses] = useState([]);
  const [selectedCourseId, setSelectedCourseId] = useState(1);
  const [funnelData, setFunnelData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [simulating, setSimulating] = useState(false);

  const [campaigns, setCampaigns] = useState([]);
  const [campaignsLoading, setCampaignsLoading] = useState(true);

  const loadTrendingAndCourses = useCallback(async () => {
    try {
      const [trendingData, coursesData] = await Promise.all([
        request('/api/v1/analytics/trending'),
        request('/api/v1/analytics/courses'),
      ]);
      setTrending(trendingData || []);
      setCourses(coursesData || []);
      if (coursesData && coursesData.length > 0) {
        setSelectedCourseId((prev) => prev || coursesData[0].courseId);
      }
    } catch (err) {
      console.error('Failed to load analytics:', err);
    }
  }, []);

  const loadCampaigns = useCallback(async () => {
    try {
      const data = await request('/api/v1/analytics/campaigns');
      setCampaigns(data || []);
    } catch (err) {
      console.error('Failed to load campaign metrics:', err);
    } finally {
      setCampaignsLoading(false);
    }
  }, []);

  const loadFunnel = useCallback(async (courseId) => {
    setLoading(true);
    try {
      const data = await request(`/api/v1/analytics/funnel/${courseId}`);
      setFunnelData(data);
    } catch (err) {
      console.error('Failed to load funnel:', err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadTrendingAndCourses();
    loadCampaigns();
  }, [loadTrendingAndCourses, loadCampaigns]);

  useEffect(() => {
    if (selectedCourseId) {
      loadFunnel(selectedCourseId);
    }
  }, [selectedCourseId, loadFunnel]);

  const handleSimulateEvent = async (eventType) => {
    setSimulating(true);
    try {
      await request('/api/v1/analytics/events', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          userId: 3,
          courseId: Number(selectedCourseId),
          eventType,
        }),
      });
      await Promise.all([loadFunnel(selectedCourseId), loadTrendingAndCourses()]);
    } catch (err) {
      console.error('Failed to record event:', err);
    } finally {
      setSimulating(false);
    }
  };

  const chartSeries = funnelData && funnelData.funnelStages
    ? Object.entries(funnelData.funnelStages).map(([stage, count]) => ({
        stage: stage.replace(/_/g, ' '),
        rawStage: stage,
        count,
      }))
    : [];

  const totalEvents = chartSeries.reduce((sum, s) => sum + Number(s.count || 0), 0);

  return (
    <div style={{ maxWidth: '1200px', margin: '0 auto', padding: '28px 24px 48px', fontFamily: 'var(--em-font)' }}>
      <header style={{ marginBottom: '24px' }}>
        <h1 style={{ margin: '0 0 6px', fontSize: '26px', fontWeight: 700, color: '#0f172a', letterSpacing: '-0.02em' }}>Growth &amp; Funnel Analytics</h1>
        <p style={{ margin: 0, color: '#64748b', fontSize: '14px' }}>
          Features 2, 3, 17, 18 &amp; 19 — Trending courses, conversion funnel drop-off, ad ROI, CSV audit exports, and multi-channel social auto-poster.
        </p>
      </header>

      {/* Feature 17: Trending Courses */}
      <section style={{ background: '#fff', border: '1px solid #e2e8f0', borderRadius: '12px', padding: '20px', marginBottom: '24px', boxShadow: '0 1px 2px rgba(15, 23, 42, 0.04)' }}>
        <h2 style={{ margin: '0 0 14px' }}>Trending Courses (Last 7 Days)</h2>
        {trending.length === 0 ? (
          <p style={{ color: '#6b7280' }}>No trending data available yet.</p>
        ) : (
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
              <thead>
                <tr style={{ borderBottom: '2px solid #e5e7eb', color: '#374151' }}>
                  <th style={{ padding: '10px' }}>Rank</th>
                  <th style={{ padding: '10px' }}>Course Title</th>
                  <th style={{ padding: '10px' }}>Price</th>
                  <th style={{ padding: '10px' }}>Searches (7d)</th>
                  <th style={{ padding: '10px' }}>Purchases (7d)</th>
                  <th style={{ padding: '10px' }}>Trend Score</th>
                </tr>
              </thead>
              <tbody>
                {trending.map((course, idx) => (
                  <tr key={course.courseId} style={{ borderBottom: '1px solid #f3f4f6' }}>
                    <td style={{ padding: '10px', fontWeight: 'bold' }}>#{idx + 1}</td>
                    <td style={{ padding: '10px' }}>{course.title}</td>
                    <td style={{ padding: '10px' }}>${Number(course.price).toFixed(2)}</td>
                    <td style={{ padding: '10px' }}>{course.searches7d}</td>
                    <td style={{ padding: '10px' }}>{course.purchases7d}</td>
                    <td style={{ padding: '10px' }}>
                      <span style={{ background: '#eef2ff', color: '#4f46e5', border: '1px solid #c7d2fe', padding: '4px 10px', borderRadius: '999px', fontWeight: 600 }}>
                        {course.trendScore} pts
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {/* Feature 18: Course Funnel Drop-Off */}
      <section style={{ background: '#fff', border: '1px solid #e2e8f0', borderRadius: '12px', padding: '20px', boxShadow: '0 1px 2px rgba(15, 23, 42, 0.04)' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px', marginBottom: '16px' }}>
          <div>
            <h2 style={{ margin: 0 }}>Course Funnel Drop-Off Analysis</h2>
            {funnelData && (
              <p style={{ margin: '4px 0 0', color: '#059669', fontWeight: 600 }}>
                Overall View-to-Purchase Conversion Rate: {funnelData.overallConversionRatePercent}%
              </p>
            )}
          </div>

          <div>
            <label htmlFor="course-select" style={{ marginRight: '8px', fontWeight: 500 }}>Select Course:</label>
            <select
              id="course-select"
              value={selectedCourseId}
              onChange={(e) => setSelectedCourseId(Number(e.target.value))}
              style={{ padding: '8px 12px', borderRadius: '6px', border: '1px solid #d1d5db' }}
            >
              {courses.map((c) => (
                <option key={c.courseId} value={c.courseId}>
                  {c.title}
                </option>
              ))}
            </select>
          </div>
        </div>

        {/* Live Event Simulator for Demo / Testing */}
        <div style={{ background: '#f9fafb', padding: '12px', borderRadius: '8px', marginBottom: '20px', display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
          <span style={{ fontSize: '14px', fontWeight: 600, color: '#374151', marginRight: '6px' }}>
            Record Live Event:
          </span>
          {['PAGE_VIEW', 'SEARCH', 'ADD_TO_CART', 'CHECKOUT_START', 'PURCHASE', 'ABANDON'].map((evt) => (
            <button
              key={evt}
              type="button"
              disabled={simulating}
              onClick={() => handleSimulateEvent(evt)}
              style={{
                padding: '6px 10px',
                fontSize: '12px',
                borderRadius: '6px',
                border: '1px solid #d1d5db',
                background: '#fff',
                cursor: 'pointer',
              }}
            >
              + {evt}
            </button>
          ))}
        </div>

        {loading ? (
          <p>Loading funnel metrics...</p>
        ) : totalEvents === 0 ? (
          <p style={{ color: '#6b7280', padding: '20px 0' }}>
            No funnel events recorded for this course yet. Use the buttons above to simulate student interactions.
          </p>
        ) : (
          <div style={{ width: '100%', height: 320 }}>
            <ResponsiveContainer>
              <BarChart data={chartSeries} margin={{ top: 10, right: 20, left: 0, bottom: 10 }}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} />
                <XAxis dataKey="stage" />
                <YAxis allowDecimals={false} />
                <Tooltip />
                <Bar dataKey="count" radius={[6, 6, 0, 0]}>
                  {chartSeries.map((entry) => (
                    <Cell key={entry.rawStage} fill={STAGE_COLORS[entry.rawStage] || '#4f46e5'} />
                  ))}
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          </div>
        )}
      </section>

      <AdCampaignSection
        campaigns={campaigns}
        loading={campaignsLoading}
        onCampaignsChange={setCampaigns}
      />
      <SocialAutoPosterSection
        courses={courses}
        campaigns={campaigns}
      />
    </div>
  );
}
