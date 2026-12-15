import { sleep, check } from 'k6';
import http from 'k6/http';
import { BASE_URL, assertLocalTarget, getAuthHeaders, hitHealth } from './common.js';

assertLocalTarget();

export const options = {
  stages: [
    { duration: '30s', target: 5 },
    { duration: '1m', target: 10 },
    { duration: '30s', target: 0 },
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<400'],
  },
};

export default function () {
  hitHealth();
  const h = getAuthHeaders();
  const r1 = http.get(`${BASE_URL}/api/requests`, { headers: h });
  const r2 = http.get(`${BASE_URL}/api/helpers/leaderboard`, { headers: h });
  check(r1, { 'requests ok/unauth': (r) => r.status === 200 || r.status === 401 });
  check(r2, { 'leaderboard ok/unauth': (r) => r.status === 200 || r.status === 401 });
  sleep(1);
}
