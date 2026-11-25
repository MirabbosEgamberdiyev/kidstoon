import http from 'k6/http';
import { check, sleep, group } from 'k6';
import { Counter, Rate, Trend } from 'k6/metrics';

// Custom Metrics
const browseLatency = new Trend('kidstoon_browse_latency_ms');
const failedRequests = new Rate('kidstoon_failed_requests_rate');
const activeVUsCount = new Counter('kidstoon_active_vus_total');

export const options = {
  scenarios: {
    steady_creators: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '30s', target: 200 }, // Warm-up
        { duration: '1m', target: 500 },  // Ramp to 500 concurrent active creators
        { duration: '2m', target: 500 },  // Sustained peak load
        { duration: '30s', target: 0 },   // Graceful ramp-down
      ],
      gracefulRampDown: '15s',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<300', 'p(99)<800'], // 95% of requests under 300ms, 99% under 800ms
    http_req_failed: ['rate<0.01'],               // Error rate < 1%
    kidstoon_failed_requests_rate: ['rate<0.01'],
  },
};

const BASE_URL = __ENV.API_BASE_URL || 'http://localhost:8080';
const AUTH_TOKEN = __ENV.AUTH_TOKEN || 'test-mock-bearer-token';

const headers = {
  'Content-Type': 'application/json',
  'Accept': 'application/json',
  'Authorization': `Bearer ${AUTH_TOKEN}`,
  'X-Tenant-Id': '00000000-0000-0000-0000-000000000001',
};

export default function () {
  activeVUsCount.add(1);

  group('01_HealthAndReadiness', function () {
    const res = http.get(`${BASE_URL}/actuator/health`);
    check(res, {
      'healthcheck status is 200': (r) => r.status === 200,
    }) || failedRequests.add(1);
  });

  sleep(0.5);

  group('02_BrowseCachedPlans', function () {
    const start = Date.now();
    const res = http.get(`${BASE_URL}/api/v1/billing/plans`, { headers });
    browseLatency.add(Date.now() - start);

    const ok = check(res, {
      'plans status is 200': (r) => r.status === 200,
      'plans list returned': (r) => JSON.parse(r.body).length >= 0,
      'cache header present': (r) => r.headers['Cache-Control'] !== undefined,
    });
    if (!ok) failedRequests.add(1);
  });

  sleep(1);

  group('03_CheckBalanceAndLedger', function () {
    const balRes = http.get(`${BASE_URL}/api/v1/billing/balance`, { headers });
    check(balRes, {
      'balance status is 200 or 401': (r) => r.status === 200 || r.status === 401,
    }) || failedRequests.add(1);

    const ledgerRes = http.get(`${BASE_URL}/api/v1/billing/ledger?page=0&size=20`, { headers });
    check(ledgerRes, {
      'ledger status is 200 or 401': (r) => r.status === 200 || r.status === 401,
    }) || failedRequests.add(1);
  });

  sleep(1);

  group('04_QuoteCalculation', function () {
    const payload = JSON.stringify({
      durationSec: 60,
      formats: ['LANDSCAPE_16_9', 'SHORTS_9_16'],
      languages: ['uz', 'ru'],
      qualityMode: 'STANDARD',
    });

    const res = http.post(`${BASE_URL}/api/v1/billing/quote`, payload, { headers });
    check(res, {
      'quote status is 200 or 401': (r) => r.status === 200 || r.status === 401,
    }) || failedRequests.add(1);
  });

  sleep(1);

  group('05_BrowseJobsList', function () {
    const res = http.get(`${BASE_URL}/api/v1/jobs?page=0&size=20`, { headers });
    check(res, {
      'jobs list status is 200 or 401': (r) => r.status === 200 || r.status === 401,
    }) || failedRequests.add(1);
  });

  sleep(2);
}
