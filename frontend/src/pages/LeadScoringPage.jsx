import { useCallback, useEffect, useState } from "react";
import {
  createLead,
  getPrioritizedLeads,
  getScoringConfig,
  recalculateAllLeads,
  recordLeadSignal,
  updateLeadStage,
  updateScoringConfig,
} from "../services/leadScoringService";
import "../styles/leadScoring.css";

const STAGES = ["LEAD", "ATTENDED_DEMO", "ENROLLED", "LOST"];
const SIGNAL_TYPES = [
  "PAGE_VIEW",
  "SEARCH",
  "INQUIRY",
  "WEBINAR",
  "ADD_TO_CART",
  "CHECKOUT_START",
  "PURCHASE",
  "ABANDON",
];

export default function LeadScoringPage() {
  const [leads, setLeads] = useState([]);
  const [config, setConfig] = useState(null);
  const [stageFilter, setStageFilter] = useState("");
  const [tierFilter, setTierFilter] = useState("");

  const [newName, setNewName] = useState("");
  const [newEmail, setNewEmail] = useState("");
  const [newPhone, setNewPhone] = useState("");
  const [newPageId, setNewPageId] = useState("");

  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [showWeights, setShowWeights] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [leadList, scoringCfg] = await Promise.all([
        getPrioritizedLeads({ stage: stageFilter, tier: tierFilter }),
        getScoringConfig(),
      ]);
      setLeads(leadList);
      setConfig(scoringCfg);
      setError("");
    } catch (err) {
      setError(err.message || "Failed to load lead scoring data.");
    } finally {
      setLoading(false);
    }
  }, [stageFilter, tierFilter]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  async function handleRecalculateAll() {
    setBusy(true);
    setError("");
    try {
      await recalculateAllLeads(stageFilter);
      await loadData();
    } catch (err) {
      setError(err.message || "Recalculation failed.");
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateLead(e) {
    e.preventDefault();
    if (!newName.trim() || !newEmail.trim()) return;
    setBusy(true);
    setError("");
    try {
      await createLead({
        name: newName.trim(),
        email: newEmail.trim(),
        phone: newPhone.trim() || null,
        pageId: newPageId ? Number(newPageId) : null,
        stage: "LEAD",
      });
      setNewName("");
      setNewEmail("");
      setNewPhone("");
      setNewPageId("");
      await loadData();
    } catch (err) {
      setError(err.message || "Could not create lead.");
    } finally {
      setBusy(false);
    }
  }

  async function handleStageChange(leadId, nextStage) {
    setBusy(true);
    setError("");
    try {
      await updateLeadStage(leadId, nextStage);
      await loadData();
    } catch (err) {
      setError(err.message || "Failed to update lead stage.");
    } finally {
      setBusy(false);
    }
  }

  async function handleLogSignal(leadId, eventType) {
    if (!eventType) return;
    setBusy(true);
    setError("");
    try {
      await recordLeadSignal(leadId, { eventType });
      await loadData();
    } catch (err) {
      setError(err.message || "Failed to log engagement signal.");
    } finally {
      setBusy(false);
    }
  }

  function handleWeightInput(eventType, value) {
    setConfig((prev) => ({
      ...prev,
      eventWeights: {
        ...prev.eventWeights,
        [eventType]: Number(value) || 0,
      },
    }));
  }

  async function handleSaveWeights(e) {
    e.preventDefault();
    if (!config) return;
    setBusy(true);
    setError("");
    try {
      await updateScoringConfig(config);
      await loadData();
    } catch (err) {
      setError(err.message || "Failed to save scoring weights.");
    } finally {
      setBusy(false);
    }
  }

  const hotCount = leads.filter((l) => l.priorityTier === "HOT").length;
  const warmCount = leads.filter((l) => l.priorityTier === "WARM").length;
  const coldCount = leads.filter((l) => l.priorityTier === "COLD").length;

  return (
    <div className="ls-container">
      <header className="ls-header">
        <div>
          <h2>Lead Scoring &amp; Prioritization</h2>
          <p className="ls-subtitle">
            Ranks prospective students using funnel engagement signals, recency decay, and pipeline stage
          </p>
        </div>
        <div className="ls-actions">
          <button
            type="button"
            className="ls-btn-secondary"
            onClick={() => setShowWeights((v) => !v)}
          >
            {showWeights ? "Hide Weights" : "Configure Weights"}
          </button>
          <button
            type="button"
            className="ls-btn-primary"
            disabled={busy}
            onClick={handleRecalculateAll}
          >
            {busy ? "Scoring..." : "Recalculate All Scores"}
          </button>
        </div>
      </header>

      {error && <div className="ls-error">{error}</div>}

      <section className="ls-summary-grid">
        <div className="ls-stat-card">
          <span className="ls-stat-label">Total Ranked Leads</span>
          <strong className="ls-stat-value">{leads.length}</strong>
        </div>
        <div className="ls-stat-card hot">
          <span className="ls-stat-label">Hot Priority</span>
          <strong className="ls-stat-value">{hotCount}</strong>
        </div>
        <div className="ls-stat-card warm">
          <span className="ls-stat-label">Warm Priority</span>
          <strong className="ls-stat-value">{warmCount}</strong>
        </div>
        <div className="ls-stat-card cold">
          <span className="ls-stat-label">Cold Priority</span>
          <strong className="ls-stat-value">{coldCount}</strong>
        </div>
      </section>

      {showWeights && config && (
        <form className="ls-card ls-weights-panel" onSubmit={handleSaveWeights}>
          <h3>Signal Weight Configuration</h3>
          <div className="ls-weights-grid">
            {Object.entries(config.eventWeights).map(([eventType, weight]) => (
              <label key={eventType} className="ls-weight-item">
                <span>{eventType}</span>
                <input
                  type="number"
                  value={weight}
                  onChange={(e) => handleWeightInput(eventType, e.target.value)}
                />
              </label>
            ))}
          </div>
          <button type="submit" className="ls-btn-primary" disabled={busy}>
            Save &amp; Rescore Leads
          </button>
        </form>
      )}

      <section className="ls-card">
        <h3>Capture New Lead</h3>
        <form className="ls-add-form" onSubmit={handleCreateLead}>
          <input
            type="text"
            placeholder="Full name *"
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            required
          />
          <input
            type="email"
            placeholder="Email address *"
            value={newEmail}
            onChange={(e) => setNewEmail(e.target.value)}
            required
          />
          <input
            type="text"
            placeholder="Phone (optional)"
            value={newPhone}
            onChange={(e) => setNewPhone(e.target.value)}
          />
          <input
            type="number"
            min="1"
            placeholder="Landing Page ID (optional)"
            value={newPageId}
            onChange={(e) => setNewPageId(e.target.value)}
          />
          <button type="submit" className="ls-btn-primary" disabled={busy}>
            Add &amp; Score Lead
          </button>
        </form>
      </section>

      <section className="ls-card">
        <div className="ls-toolbar">
          <h3>Prioritized Lead Queue</h3>
          <div className="ls-filters">
            <select value={stageFilter} onChange={(e) => setStageFilter(e.target.value)}>
              <option value="">All Stages</option>
              {STAGES.map((st) => (
                <option key={st} value={st}>
                  {st}
                </option>
              ))}
            </select>
            <select value={tierFilter} onChange={(e) => setTierFilter(e.target.value)}>
              <option value="">All Tiers</option>
              <option value="HOT">HOT</option>
              <option value="WARM">WARM</option>
              <option value="COLD">COLD</option>
            </select>
          </div>
        </div>

        {loading ? (
          <p className="ls-muted">Calculating lead scores...</p>
        ) : leads.length === 0 ? (
          <p className="ls-muted">No leads found for the selected filters.</p>
        ) : (
          <div className="ls-table-wrap">
            <table className="ls-table">
              <thead>
                <tr>
                  <th>Rank</th>
                  <th>Lead</th>
                  <th>Priority</th>
                  <th>Score</th>
                  <th>Stage</th>
                  <th>Engagement Breakdown</th>
                  <th>Log Signal</th>
                </tr>
              </thead>
              <tbody>
                {leads.map((lead) => (
                  <tr key={lead.leadId}>
                    <td className="ls-rank">#{lead.rank}</td>
                    <td>
                      <div className="ls-lead-name">{lead.name}</div>
                      <div className="ls-lead-meta">{lead.email}</div>
                      {lead.landingPageTitle && (
                        <div className="ls-lead-meta">Page: {lead.landingPageTitle}</div>
                      )}
                    </td>
                    <td>
                      <span className={`ls-tier-badge ${lead.priorityTier.toLowerCase()}`}>
                        {lead.priorityTier}
                      </span>
                    </td>
                    <td>
                      <strong className="ls-score-num">{lead.score}</strong>
                    </td>
                    <td>
                      <select
                        value={lead.stage}
                        disabled={busy}
                        onChange={(e) => handleStageChange(lead.leadId, e.target.value)}
                      >
                        {STAGES.map((st) => (
                          <option key={st} value={st}>
                            {st}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td>
                      {Object.keys(lead.signalCounts || {}).length === 0 ? (
                        <span className="ls-muted">No funnel signals yet</span>
                      ) : (
                        <div className="ls-signals">
                          {Object.entries(lead.signalCounts).map(([evt, count]) => (
                            <span key={evt} className="ls-signal-pill">
                              {evt}: {count}
                            </span>
                          ))}
                        </div>
                      )}
                    </td>
                    <td>
                      <select
                        defaultValue=""
                        disabled={busy}
                        onChange={(e) => {
                          const val = e.target.value;
                          e.target.value = "";
                          handleLogSignal(lead.leadId, val);
                        }}
                      >
                        <option value="" disabled>
                          + Add signal...
                        </option>
                        {SIGNAL_TYPES.map((sig) => (
                          <option key={sig} value={sig}>
                            {sig}
                          </option>
                        ))}
                      </select>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
