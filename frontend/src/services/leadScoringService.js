import { request } from "./apiClient";

export function getPrioritizedLeads({ stage = "", tier = "" } = {}) {
  const params = new URLSearchParams();
  if (stage) params.set("stage", stage);
  if (tier) params.set("tier", tier);
  const query = params.toString() ? `?${params.toString()}` : "";
  return request(`/api/leads/prioritized${query}`);
}

export function createLead(payload) {
  return request("/api/leads", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
}

export function recalculateAllLeads(stage = "") {
  const query = stage ? `?stage=${encodeURIComponent(stage)}` : "";
  return request(`/api/leads/recalculate${query}`, {
    method: "POST",
  });
}

export function recalculateSingleLead(leadId) {
  return request(`/api/leads/${encodeURIComponent(leadId)}/recalculate`, {
    method: "POST",
  });
}

export function updateLeadStage(leadId, stage) {
  return request(`/api/leads/${encodeURIComponent(leadId)}/stage`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ stage }),
  });
}

export function recordLeadSignal(leadId, payload) {
  return request(`/api/leads/${encodeURIComponent(leadId)}/signals`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
}

export function getScoringConfig() {
  return request("/api/leads/scoring-config");
}

export function updateScoringConfig(config) {
  return request("/api/leads/scoring-config", {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(config),
  });
}
