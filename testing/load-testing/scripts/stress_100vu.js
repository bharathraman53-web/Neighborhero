import { sleep, check } from 'k6';
import http from 'k6/http';
import { BASE_URL, assertLocalTarget, getAuthHeaders, hitHealth } from './common.js';

assertLocalTarget();

export const options = {
  stages: [
    { duration: '30s', target: 25 },
    { duration: '1m', target: 50 },
    { duration: '1m', target: 100 },
    { duration: '30s', target: 0 },
  ],
  thresholds: {
    http_req_failed: ['rate<0.05'],
    http_req_duration: ['p(95)<1500'],
  },
};

export default function () {
  hitHealth();
  const res = http.get(`${BASE_URL}/api/requests`, { headers: getAuthHeaders() });
  check(res, { 'no 5xx under stress': (r) => r.status < 500 });
  sleep(0.3);
}
