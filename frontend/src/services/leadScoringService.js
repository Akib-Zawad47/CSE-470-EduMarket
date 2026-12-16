const API_BASE = import.meta.env.VITE_API_BASE_URL || "http://localhost:8080/api";

async function parseResponse(res) {
  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const body = await res.json();
      if (body.message) message = body.message;
    } catch {
      // Ignore non-JSON error responses
    }
    throw new Error(message);
  }
  return res.json();
}

export function getPrioritizedLeads({ stage = "", tier = "" } = {}) {
  const params = new URLSearchParams();
  if (stage) params.set("stage", stage);
  if (tier) params.set("tier", tier);
  const query = params.toString() ? `?${params.toString()}` : "";
  return fetch(`${API_BASE}/leads/prioritized${query}`).then(parseResponse);
}

export function createLead(payload) {
  return fetch(`${API_BASE}/leads`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  }).then(parseResponse);
}

export function recalculateAllLeads(stage = "") {
  const query = stage ? `?stage=${encodeURIComponent(stage)}` : "";
  return fetch(`${API_BASE}/leads/recalculate${query}`, {
    method: "POST",
  }).then(parseResponse);
}

export function recalculateSingleLead(leadId) {
  return fetch(`${API_BASE}/leads/${leadId}/recalculate`, {
    method: "POST",
  }).then(parseResponse);
}

export function updateLeadStage(leadId, stage) {
  return fetch(`${API_BASE}/leads/${leadId}/stage`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ stage }),
  }).then(parseResponse);
}

export function recordLeadSignal(leadId, payload) {
  return fetch(`${API_BASE}/leads/${leadId}/signals`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  }).then(parseResponse);
}

export function getScoringConfig() {
  return fetch(`${API_BASE}/leads/scoring-config`).then(parseResponse);
}

export function updateScoringConfig(config) {
  return fetch(`${API_BASE}/leads/scoring-config`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(config),
  }).then(parseResponse);
}
