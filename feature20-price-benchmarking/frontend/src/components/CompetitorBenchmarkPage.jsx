import React, { useEffect, useState } from 'react';

const API_BASE = 'http://localhost:8080/api/benchmarks';

function positionBadge(position) {
  if (position === 'CHEAPER') return 'badge-cheaper';
  if (position === 'COMPETITIVE') return 'badge-competitive';
  if (position === 'EXPENSIVE') return 'badge-expensive';
  return 'badge-nodata';
}

export default function CompetitorBenchmarkPage() {
  const [reports, setReports] = useState([]);
  const [selectedCourseId, setSelectedCourseId] = useState(null);
  const [activeReport, setActiveReport] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  // Form inputs
  const [competitorName, setCompetitorName] = useState('');
  const [competitorPrice, setCompetitorPrice] = useState('');
  const [competitionUrl, setCompetitionUrl] = useState('');

  const loadAll = async (keepCourseId = selectedCourseId) => {
    try {
      const res = await fetch(API_BASE);
      if (!res.ok) throw new Error('Failed to load competitor benchmarks');
      const data = await res.json();
      setReports(data);
      const targetId = keepCourseId ?? (data.length > 0 ? data[0].courseId : null);
      if (targetId != null) {
        setSelectedCourseId(targetId);
        const matched = data.find((r) => r.courseId === targetId) || data[0];
        setActiveReport(matched || null);
      }
      setError('');
    } catch (err) {
      setError(err.message);
    }
  };

  useEffect(() => {
    loadAll();
  }, []);

  const handleSelectCourse = (courseId) => {
    const id = Number(courseId);
    setSelectedCourseId(id);
    const matched = reports.find((r) => r.courseId === id);
    setActiveReport(matched || null);
  };

  const handleAddCompetitor = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    try {
      const res = await fetch(API_BASE, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          courseId: selectedCourseId,
          competitorName,
          competitorPrice: Number(competitorPrice),
          competitionUrl,
        }),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Could not add competitor price');
      setCompetitorName('');
      setCompetitorPrice('');
      setCompetitionUrl('');
      setNotice(`Added ${data.competitorName} (৳${data.competitorPrice}) and recalculated benchmark.`);
      loadAll(selectedCourseId);
    } catch (err) {
      setError(err.message);
    }
  };

  const handleDeleteEntry = async (recordId) => {
    setError('');
    setNotice('');
    try {
      const res = await fetch(`${API_BASE}/${recordId}`, { method: 'DELETE' });
      if (!res.ok) throw new Error('Could not remove record');
      setNotice('Competitor listing deleted and benchmark recalculated.');
      loadAll(selectedCourseId);
    } catch (err) {
      setError(err.message);
    }
  };

  // Compute max price for scaling the comparison chart bars cleanly
  const chartMax = activeReport
    ? Math.max(
        Number(activeReport.eduMarketPrice || 0),
        Number(activeReport.averageCompetitorPrice || 0),
        ...activeReport.entries.map((e) => Number(e.competitorPrice || 0)),
        1
      )
    : 1;

  return (
    <div className="shoily-page">
      <div className="shoily-container">
        <div className="shoily-header">
          <div>
            <h1 className="shoily-title">Competitor Price Benchmarking Tool</h1>
            <p className="shoily-subtitle">
              Feature 20 — Market positioning metrics, % price differences, and visual price comparison charts.
            </p>
          </div>
          <div className="shoily-form-row">
            <select
              className="shoily-select"
              value={selectedCourseId || ''}
              onChange={(e) => handleSelectCourse(e.target.value)}
            >
              {reports.map((r) => (
                <option key={r.courseId} value={r.courseId}>
                  {r.courseTitle} (৳{r.eduMarketPrice})
                </option>
              ))}
            </select>
            <button className="shoily-btn shoily-btn-secondary" onClick={() => loadAll(selectedCourseId)}>
              Refresh
            </button>
          </div>
        </div>

        {error && <div className="shoily-alert-error">{error}</div>}
        {notice && <div className="shoily-alert-success">{notice}</div>}

        {activeReport && (
          <>
            <div className="shoily-kpi-grid">
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">EduMarket Price</div>
                <div className="shoily-kpi-value">৳{activeReport.eduMarketPrice}</div>
                <div className="shoily-kpi-sub">{activeReport.courseTitle}</div>
              </div>
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">Competitor Average</div>
                <div className="shoily-kpi-value">
                  {activeReport.competitorCount > 0 ? `৳${activeReport.averageCompetitorPrice}` : 'N/A'}
                </div>
                <div className="shoily-kpi-sub">
                  Diff: {activeReport.priceDifferenceFromAverage > 0 ? '+' : ''}
                  {activeReport.priceDifferenceFromAverage} ({activeReport.percentageDifferenceFromAverage}%)
                </div>
              </div>
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">Competitor Range</div>
                <div className="shoily-kpi-value">
                  {activeReport.competitorCount > 0
                    ? `৳${activeReport.lowestCompetitorPrice} - ৳${activeReport.highestCompetitorPrice}`
                    : 'N/A'}
                </div>
                <div className="shoily-kpi-sub">
                  Across {activeReport.competitorCount} tracked competitor(s)
                </div>
              </div>
              <div className="shoily-kpi-card">
                <div className="shoily-kpi-label">Market Position</div>
                <div className="shoily-kpi-value">
                  <span className={`shoily-badge ${positionBadge(activeReport.marketPosition)}`}>
                    {activeReport.marketPosition}
                  </span>
                </div>
                <div className="shoily-kpi-sub">Threshold: ±5% of market average</div>
              </div>
            </div>

            <div className="shoily-card" style={{ borderLeft: '4px solid #2563eb' }}>
              <strong>Pricing Insight:</strong> {activeReport.recommendation}
            </div>

            <div className="shoily-card">
              <h2 className="shoily-card-title">
                Visual Price Comparison Chart — {activeReport.courseTitle}
              </h2>
              <div className="benchmark-chart">
                <div className="benchmark-bar-row">
                  <div className="benchmark-bar-label">EduMarket (Ours)</div>
                  <div className="benchmark-bar-track">
                    <div
                      className="benchmark-bar-fill benchmark-bar-edumarket"
                      style={{
                        width: `${Math.max((Number(activeReport.eduMarketPrice) / chartMax) * 100, 8)}%`,
                      }}
                    >
                      Our Price
                    </div>
                  </div>
                  <div className="benchmark-bar-value">৳{activeReport.eduMarketPrice}</div>
                </div>

                {activeReport.competitorCount > 0 && (
                  <div className="benchmark-bar-row">
                    <div className="benchmark-bar-label">Market Average</div>
                    <div className="benchmark-bar-track">
                      <div
                        className="benchmark-bar-fill benchmark-bar-avg"
                        style={{
                          width: `${Math.max((Number(activeReport.averageCompetitorPrice) / chartMax) * 100, 8)}%`,
                        }}
                      >
                        Avg
                      </div>
                    </div>
                    <div className="benchmark-bar-value">৳{activeReport.averageCompetitorPrice}</div>
                  </div>
                )}

                {activeReport.entries.map((entry) => (
                  <div key={entry.recordId} className="benchmark-bar-row">
                    <div className="benchmark-bar-label">{entry.competitorName}</div>
                    <div className="benchmark-bar-track">
                      <div
                        className="benchmark-bar-fill benchmark-bar-competitor"
                        style={{
                          width: `${Math.max((Number(entry.competitorPrice) / chartMax) * 100, 8)}%`,
                        }}
                      >
                        {entry.percentageDiffVsCompetitor > 0 ? `+${entry.percentageDiffVsCompetitor}%` : `${entry.percentageDiffVsCompetitor}%`} vs comp
                      </div>
                    </div>
                    <div className="benchmark-bar-value">৳{entry.competitorPrice}</div>
                  </div>
                ))}
              </div>
            </div>

            <div className="shoily-card">
              <h2 className="shoily-card-title">Add Competitor Price</h2>
              <form onSubmit={handleAddCompetitor} className="shoily-form-row">
                <input
                  className="shoily-input"
                  placeholder="Competitor name (e.g., Coursera) *"
                  value={competitorName}
                  onChange={(e) => setCompetitorName(e.target.value)}
                  required
                />
                <input
                  className="shoily-input"
                  type="number"
                  step="0.01"
                  min="0"
                  placeholder="Competitor price *"
                  value={competitorPrice}
                  onChange={(e) => setCompetitorPrice(e.target.value)}
                  required
                />
                <input
                  className="shoily-input"
                  placeholder="Listing URL (optional)"
                  value={competitionUrl}
                  onChange={(e) => setCompetitionUrl(e.target.value)}
                />
                <button type="submit" className="shoily-btn">
                  + Add Competitor Price
                </button>
              </form>
            </div>

            <div className="shoily-card">
              <h2 className="shoily-card-title">Tracked Competitors & Market Overview</h2>
              {activeReport.entries.length === 0 ? (
                <p className="shoily-subtitle">No competitor entries recorded for this course yet.</p>
              ) : (
                <div className="shoily-table-wrap">
                  <table className="shoily-table">
                    <thead>
                      <tr>
                        <th>Competitor</th>
                        <th>Competitor Price</th>
                        <th>EduMarket Difference</th>
                        <th>% Diff vs Competitor</th>
                        <th>URL</th>
                        <th>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {activeReport.entries.map((entry) => (
                        <tr key={entry.recordId}>
                          <td><strong>{entry.competitorName}</strong></td>
                          <td>৳{entry.competitorPrice}</td>
                          <td>
                            {entry.differenceFromEduMarket > 0 ? '+' : ''}
                            ৳{entry.differenceFromEduMarket}
                          </td>
                          <td>
                            {entry.percentageDiffVsCompetitor > 0 ? '+' : ''}
                            {entry.percentageDiffVsCompetitor}%
                          </td>
                          <td>
                            {entry.competitionUrl ? (
                              <a href={entry.competitionUrl} target="_blank" rel="noreferrer">
                                View
                              </a>
                            ) : (
                              '-'
                            )}
                          </td>
                          <td>
                            <button
                              className="shoily-btn shoily-btn-danger"
                              onClick={() => handleDeleteEntry(entry.recordId)}
                            >
                              Delete
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </>
        )}

        <div className="shoily-card">
          <h2 className="shoily-card-title">All Courses Benchmark Summary</h2>
          <div className="shoily-table-wrap">
            <table className="shoily-table">
              <thead>
                <tr>
                  <th>Course</th>
                  <th>EduMarket Price</th>
                  <th>Market Avg</th>
                  <th>% Difference</th>
                  <th>Position</th>
                </tr>
              </thead>
              <tbody>
                {reports.map((r) => (
                  <tr
                    key={r.courseId}
                    style={{ cursor: 'pointer' }}
                    onClick={() => handleSelectCourse(r.courseId)}
                  >
                    <td><strong>{r.courseTitle}</strong></td>
                    <td>৳{r.eduMarketPrice}</td>
                    <td>{r.competitorCount > 0 ? `৳${r.averageCompetitorPrice}` : '-'}</td>
                    <td>
                      {r.competitorCount > 0 ? `${r.percentageDifferenceFromAverage}%` : '-'}
                    </td>
                    <td>
                      <span className={`shoily-badge ${positionBadge(r.marketPosition)}`}>
                        {r.marketPosition}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  );
}
