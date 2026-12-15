import { sleep, check } from 'k6';
import http from 'k6/http';
import { BASE_URL, assertLocalTarget, getAuthHeaders, hitHealth } from './common.js';

assertLocalTarget();

export const options = {
  vus: 10,
  duration: '15m',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500'],
  },
};

export default function () {
  hitHealth();
  const res = http.get(`${BASE_URL}/api/requests`, { headers: getAuthHeaders() });
  check(res, { 'endurance stable': (r) => r.status < 500 });
  sleep(1);
}
