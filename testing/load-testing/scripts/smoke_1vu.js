import { sleep, check } from 'k6';
import http from 'k6/http';
import { BASE_URL, assertLocalTarget, getAuthHeaders, hitHealth } from './common.js';

assertLocalTarget();

export const options = {
  vus: 1,
  duration: '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<300'],
  },
};

export default function () {
  hitHealth();
  const reqs = http.get(`${BASE_URL}/api/requests`, { headers: getAuthHeaders() });
  check(reqs, { 'requests status 200 or 401': (r) => r.status === 200 || r.status === 401 });
  sleep(1);
}
