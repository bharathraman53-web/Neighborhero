import { sleep, check } from 'k6';
import http from 'k6/http';
import { BASE_URL, assertLocalTarget, getAuthHeaders, hitHealth } from './common.js';

assertLocalTarget();

export const options = {
  stages: [
    { duration: '15s', target: 1 },
    { duration: '15s', target: 50 },
    { duration: '30s', target: 50 },
    { duration: '15s', target: 1 },
    { duration: '30s', target: 1 },
  ],
  thresholds: {
    http_req_failed: ['rate<0.05'],
    http_req_duration: ['p(95)<1200'],
  },
};

export default function () {
  hitHealth();
  const res = http.get(`${BASE_URL}/api/helpers/leaderboard`, { headers: getAuthHeaders() });
  check(res, { 'spike recovery ok': (r) => r.status < 500 });
  sleep(0.5);
}
