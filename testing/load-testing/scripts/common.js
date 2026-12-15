import http from 'k6/http';
import { check } from 'k6';

export const BASE_URL = (__ENV.NEIGHBORHERO_API_URL || 'http://localhost/neighborhero-api/public').replace(/\/$/, '');

export function assertLocalTarget() {
  if (!BASE_URL.startsWith('http://localhost') && !BASE_URL.startsWith('http://127.0.0.1')) {
    throw new Error(`Safety block: load tests only permitted against localhost/127.0.0.1, got ${BASE_URL}`);
  }
}

export function getAuthHeaders() {
  const token = __ENV.NEIGHBORHERO_LOAD_TOKEN || '';
  const headers = { 'Content-Type': 'application/json' };
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  return headers;
}

export function hitHealth() {
  const res = http.get(`${BASE_URL}/api/health`);
  check(res, { 'health status 200': (r) => r.status === 200 });
  return res;
}
