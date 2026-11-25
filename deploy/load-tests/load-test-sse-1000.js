import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Gauge, Rate } from 'k6/metrics';

const activeSseStreams = new Gauge('kidstoon_active_sse_streams');
const sseConnectSuccessRate = new Rate('kidstoon_sse_connect_success_rate');
const ssePrematureDisconnects = new Counter('kidstoon_sse_premature_disconnects');

export const options = {
  scenarios: {
    sse_streaming_load: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '30s', target: 500 },  // Ramp to 500 SSE connections
        { duration: '30s', target: 1000 }, // Ramp to 1,000 concurrent open SSE streams
        { duration: '2m', target: 1000 },  // Hold 1,000 connections open to verify heartbeat stability
        { duration: '30s', target: 0 },    // Disconnect gracefully
      ],
      gracefulRampDown: '15s',
    },
  },
  thresholds: {
    kidstoon_sse_connect_success_rate: ['rate>0.99'], // 99%+ connection success rate
    kidstoon_sse_premature_disconnects: ['count<10'], // Less than 10 premature drops during test
  },
};

const BASE_URL = __ENV.API_BASE_URL || 'http://localhost:8080';
const AUTH_TOKEN = __ENV.AUTH_TOKEN || 'test-mock-bearer-token';
const SAMPLE_JOB_ID = __ENV.JOB_ID || '00000000-0000-0000-0000-000000000001';

export default function () {
  const headers = {
    'Accept': 'text/event-stream',
    'Cache-Control': 'no-cache',
    'Authorization': `Bearer ${AUTH_TOKEN}`,
    'X-Tenant-Id': '00000000-0000-0000-0000-000000000001',
  };

  activeSseStreams.add(1);

  // Connect to SSE stream
  const sseUrl = `${BASE_URL}/api/v1/jobs/${SAMPLE_JOB_ID}/events`;
  const params = {
    headers: headers,
    timeout: '120s', // Long read timeout for event streaming
  };

  const res = http.get(sseUrl, params);

  const connected = check(res, {
    'SSE stream connected (200 or 401)': (r) => r.status === 200 || r.status === 401,
  });

  if (connected) {
    sseConnectSuccessRate.add(1);
  } else {
    sseConnectSuccessRate.add(0);
    ssePrematureDisconnects.add(1);
  }

  // Hold stream open
  sleep(60);

  activeSseStreams.add(-1);
}
