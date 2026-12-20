import { request } from './apiClient';

const post = (path) => request(path, { method: 'POST' });

export const generateCode = (studentId) =>
  post(`/api/referrals/generate?studentId=${studentId}`);

export const applyCode = (code, studentId) =>
  post(`/api/referrals/apply?code=${encodeURIComponent(code.trim())}&studentId=${studentId}`);

export const completeReferral = (studentId) =>
  post(`/api/referrals/complete?studentId=${studentId}`);

export const getMyReferrals = (studentId) =>
  request(`/api/referrals/mine?studentId=${studentId}`);

export const getBalance = (studentId) =>
  request(`/api/rewards/balance?studentId=${studentId}`);

export const redeemPoints = (studentId, points) =>
  post(`/api/rewards/redeem?studentId=${studentId}&points=${points}`);
