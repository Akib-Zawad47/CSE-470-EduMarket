import React, { useEffect, useState } from 'react';

const API_BASE = 'http://localhost:8080/api/leads';

const STAGES = [
  { key: 'LEAD', label: 'New Leads', badgeClass: 'badge-lead' },
  { key: 'ATTENDED_DEMO', label: 'Attended Demo', badgeClass: 'badge-demo' },
  { key: 'ENROLLED', label: 'Enrolled', badgeClass: 'badge-enrolled' },
  { key: 'LOST', label: 'Lost', badgeClass: 'badge-lost' },
];

export default function LeadKanbanPage() {
  const [board, setBoard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [draggedLeadId, setDraggedLeadId] = useState(null);

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');

  const loadBoard = async () => {
    try {
      setLoading(true);
      const res = await fetch(`${API_BASE}/kanban`);
      if (!res.ok) throw new Error('Failed to load Kanban board');
      const data = await res.json();
      setBoard(data);
      setError('');
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadBoard();
  }, []);

  const handleCreateLead = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    try {
      const res = await fetch(API_BASE, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ name, email, phone }),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Could not create lead');
      setName('');
      setEmail('');
      setPhone('');
      setNotice(`Added lead "${data.name}" to New Leads.`);
      loadBoard();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleMoveStage = async (leadId, targetStage) => {
    setError('');
    setNotice('');
    try {
      const res = await fetch(`${API_BASE}/${leadId}/stage?stage=${targetStage}`, {
        method: 'PATCH',
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Could not update lead stage');
      setNotice(`Moved "${data.name}" to ${data.stage} (Score: ${data.score}).`);
      loadBoard();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleDeleteLead = async (leadId) => {
    setError('');
    setNotice('');
    try {
      const res = await fetch(`${API_BASE}/${leadId}`, { method: 'DELETE' });
      if (!res.ok) throw new Error('Could not delete lead');
      setNotice('Lead removed.');
      loadBoard();
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <div className="shoily-page">
      <div className="shoily-container">
        <div className="shoily-header">
          <div>
            <h1 className="shoily-title">Student Acquisition Kanban Pipeline</h1>
            <p className="shoily-subtitle">
              Feature 9 — Drag and drop prospective students across pipeline stages with stage-transition rules.
            </p>
          </div>
          <button className="shoily-btn shoily-btn-secondary" onClick={loadBoard}>
            Refresh Board
          </button>
        </div>

        {error && <div className="shoily-alert-error">{error}</div>}
        {notice && <div className="shoily-alert-success">{notice}</div>}

        {board && (
          <div className="shoily-kpi-grid">
            <div className="shoily-kpi-card">
              <div className="shoily-kpi-label">Total Leads</div>
              <div className="shoily-kpi-value">{board.totalLeads}</div>
              <div className="shoily-kpi-sub">Active acquisition funnel</div>
            </div>
            <div className="shoily-kpi-card">
              <div className="shoily-kpi-label">Enrolled</div>
              <div className="shoily-kpi-value">{board.stageCounts?.ENROLLED ?? 0}</div>
              <div className="shoily-kpi-sub">Completed conversions</div>
            </div>
            <div className="shoily-kpi-card">
              <div className="shoily-kpi-label">Conversion Rate</div>
              <div className="shoily-kpi-value">{board.conversionRatePercent}%</div>
              <div className="shoily-kpi-sub">Enrolled / Total Leads</div>
            </div>
            <div className="shoily-kpi-card">
              <div className="shoily-kpi-label">Avg. Lead Score</div>
              <div className="shoily-kpi-value">{board.averageScore}</div>
              <div className="shoily-kpi-sub">Auto-updated on stage move</div>
            </div>
          </div>
        )}

        <div className="shoily-card">
          <h2 className="shoily-card-title">Add Prospective Student Lead</h2>
          <form onSubmit={handleCreateLead} className="shoily-form-row">
            <input
              className="shoily-input"
              placeholder="Full name *"
              value={name}
              onChange={(e) => setName(e.target.value)}
              required
            />
            <input
              className="shoily-input"
              type="email"
              placeholder="Email address *"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
            <input
              className="shoily-input"
              placeholder="Phone (optional)"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
            />
            <button type="submit" className="shoily-btn">
              + Add Lead
            </button>
          </form>
        </div>

        {loading && !board ? (
          <p>Loading Kanban pipeline...</p>
        ) : (
          board && (
            <div className="kanban-grid">
              {STAGES.map((stage) => {
                const leads = board.columns?.[stage.key] || [];
                return (
                  <div
                    key={stage.key}
                    className="kanban-col"
                    onDragOver={(e) => e.preventDefault()}
                    onDrop={() => {
                      if (draggedLeadId != null) {
                        handleMoveStage(draggedLeadId, stage.key);
                        setDraggedLeadId(null);
                      }
                    }}
                  >
                    <div className="kanban-col-header">
                      <span>{stage.label}</span>
                      <span className={`shoily-badge ${stage.badgeClass}`}>{leads.length}</span>
                    </div>

                    {leads.length === 0 ? (
                      <p style={{ fontSize: 12, color: '#64748b' }}>Drop a lead here</p>
                    ) : (
                      leads.map((lead) => (
                        <div
                          key={lead.leadId}
                          className="kanban-lead-card"
                          draggable
                          onDragStart={() => setDraggedLeadId(lead.leadId)}
                        >
                          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                            <div className="kanban-lead-name">{lead.name}</div>
                            <span className="shoily-badge badge-competitive">Score {lead.score}</span>
                          </div>
                          <div className="kanban-lead-meta">
                            <div>{lead.email}</div>
                            {lead.phone && <div>{lead.phone}</div>}
                          </div>

                          <div className="kanban-move-row">
                            {STAGES.filter((s) => s.key !== stage.key).map((target) => (
                              <button
                                key={target.key}
                                className="kanban-move-btn"
                                onClick={() => handleMoveStage(lead.leadId, target.key)}
                                title={`Move to ${target.label}`}
                              >
                                → {target.label}
                              </button>
                            ))}
                            <button
                              className="shoily-btn shoily-btn-danger"
                              onClick={() => handleDeleteLead(lead.leadId)}
                            >
                              Delete
                            </button>
                          </div>
                        </div>
                      ))
                    )}
                  </div>
                );
              })}
            </div>
          )
        )}
      </div>
    </div>
  );
}
