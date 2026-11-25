import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Rate, Trend } from 'k6/metrics';

const burstDuration = new Trend('kidstoon_burst_creation_duration_ms');
const rateLimitedCount = new Counter('kidstoon_rate_limited_429_total');
const successfulJobsCount = new Counter('kidstoon_jobs_created_total');
const serverErrorsRate = new Rate('kidstoon_burst_5xx_rate');

export const options = {
  scenarios: {
    burst_job_creation: {
      executor: 'per-vu-iterations',
      vus: 200,              // 200 virtual users executing in parallel
      iterations: 1,         // Each creates 1 job at the exact same moment
      maxDuration: '30s',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<500', 'p(99)<1500'], // p95 under 500ms
    kidstoon_burst_5xx_rate: ['rate<0.001'],         // Zero 5xx server crashes permitted
  },
};

const BASE_URL = __ENV.API_BASE_URL || 'http://localhost:8080';
const AUTH_TOKEN = __ENV.AUTH_TOKEN || 'test-mock-bearer-token';

export default function () {
  const vuId = __VU;
  const iteration = __ITER;

  const headers = {
    'Content-Type': 'application/json',
    'Accept': 'application/json',
    'Authorization': `Bearer ${AUTH_TOKEN}`,
    'X-Tenant-Id': '00000000-0000-0000-0000-000000000001',
    'X-Correlation-Id': `burst-job-${vuId}-${iteration}-${Date.now()}`,
  };

  const jobPayload = JSON.stringify({
    topic: `Qiziqarli ertaklar va quvnoq hayvonlar - Sarguzasht #${vuId}`,
    languages: ['uz', 'ru'],
    durationSec: 60,
    requestedFormats: ['LANDSCAPE_16_9', 'SHORTS_9_16'],
    publishMode: 'REQUIRE_APPROVAL',
  });

  const start = Date.now();
  const res = http.post(`${BASE_URL}/api/v1/jobs`, jobPayload, { headers });
  burstDuration.add(Date.now() - start);

  if (res.status === 200 || res.status === 201) {
    successfulJobsCount.add(1);
    check(res, {
      'job created successfully': (r) => r.status === 200 || r.status === 201,
      'job id returned': (r) => JSON.parse(r.body).id !== undefined,
    });
  } else if (res.status === 429) {
    // Graceful rate limiting from Bucket4j / distributed rate limiter
    rateLimitedCount.add(1);
  } else if (res.status >= 500) {
    serverErrorsRate.add(1);
  }

  // Brief pause before exiting
  sleep(1);
}
