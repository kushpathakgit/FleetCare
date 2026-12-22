import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '30s', target: 50 },
    { duration: '4m', target: 50 },
    { duration: '30s', target: 0 },
  ],
  thresholds: {
    http_req_duration: ['p(95)<500'],
    http_req_failed: ['rate<0.01'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080/api/v1';
const TOKEN = __ENV.ACCESS_TOKEN || '';

export default function () {
  const params = {
    headers: {
      Authorization: `Bearer ${TOKEN}`,
      'Content-Type': 'application/json',
    },
  };

  const res = http.get(`${BASE_URL}/vehicles?page=0&size=20&sortBy=createdAt&sortDir=desc`, params);
  check(res, {
    'status is 200': (r) => r.status === 200,
    'has content array': (r) => {
      try {
        return Array.isArray(r.json().content);
      } catch {
        return false;
      }
    },
  });

  sleep(0.5);
}
