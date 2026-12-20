import { request } from './apiClient';

export const getBenchmarks = () => request('/api/benchmarks');

export const addCompetitorPrice = (payload) =>
  request('/api/benchmarks', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });

export const deleteCompetitorPrice = (recordId) =>
  request(`/api/benchmarks/${recordId}`, { method: 'DELETE' });
