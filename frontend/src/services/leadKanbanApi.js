import { request } from './apiClient';

export const getKanbanBoard = () => request('/api/leads/kanban');

export const createKanbanLead = (payload) =>
  request('/api/leads/kanban', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const moveKanbanLeadStage = (leadId, targetStage) =>
  request(`/api/leads/kanban/${leadId}/stage?stage=${encodeURIComponent(targetStage)}`, {
    method: 'PATCH',
  });

export const deleteKanbanLead = (leadId) =>
  request(`/api/leads/kanban/${leadId}`, { method: 'DELETE' });
