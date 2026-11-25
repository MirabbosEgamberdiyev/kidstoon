# Service Level Objectives (SLOs) & Error Budget Policy

This document defines the production Service Level Indicators (SLIs), Service Level Objectives (SLOs), error budgets, and alerting thresholds for **KidsToon Studio**.

---

## 1. Summary Matrix

| Service Component | SLI (Service Level Indicator) | Target SLO | Measurement Window | Monthly Error Budget |
| :--- | :--- | :--- | :--- | :--- |
| **Public API Availability** | Successful HTTP responses (`status < 500`) / Total requests | **99.9 %** | 30-day rolling | **43.8 minutes** |
| **API Read Latency** | 95th percentile latency of read endpoints (`GET /api/v1/**`) | **< 300 ms** | 30-day rolling | 5 % of requests >= 300 ms |
| **Pipeline Job Success** | Jobs reaching terminal `COMPLETED` / Total non-cancelled jobs | **>= 97.0 %** | 30-day rolling | **3.0 % failed jobs** |
| **Webhook Delivery** | Payment and YouTube webhooks processed without error | **>= 99.5 %** | 30-day rolling | **0.5 % failed deliveries** |

---

## 2. PromQL Queries for SLIs

### 2.1 API Availability SLI
```promql
sum(rate(http_server_requests_seconds_count{status!~"5.."}[5m]))
/
sum(rate(http_server_requests_seconds_count[5m]))
```

### 2.2 API Read Latency SLI (p95)
```promql
histogram_quantile(0.95,
  sum(rate(http_server_requests_seconds_bucket{method="GET"}[5m])) by (le)
)
```

### 2.3 Job Success Rate SLI
```promql
sum(rate(kidstoon_jobs_completed_total[1h]))
/
(sum(rate(kidstoon_jobs_completed_total[1h])) + sum(rate(kidstoon_jobs_failed_total{reason!="USER_CANCELLED"}[1h])) + 0.001)
```

---

## 3. Multi-Window Multi-Burn-Rate Alerting

To detect incidents quickly without generating false positives, Prometheus Alertmanager fires alerts based on error budget consumption speed:

| Severity | Burn Rate | Budget Consumed | Notification Channel | Window 1 | Window 2 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Page (P1)** | 14.4x | 2 % in 1 hour | PagerDuty / On-Call Call | 1 hour | 5 minutes |
| **Ticket (P2)** | 6.0x | 5 % in 6 hours | Telegram / Ops Team | 6 hours | 30 minutes |
| **Warning (P3)**| 1.0x | 10 % in 3 days | Email / Platform Team | 3 days | 6 hours |

---

## 4. Error Budget Policy & Operational Responses

When the monthly error budget is depleted:
1. **At 50% Budget Consumed:** Development team conducts root cause analysis (RCA) on recent incidents; feature freezes may be considered if instability persists.
2. **At 80% Budget Consumed:** Non-critical deployments and schema refactoring are paused. Only bug fixes and reliability improvements are approved for production.
3. **At 100% Budget Depleted:** Complete freeze on all feature rollouts. 100% of engineering bandwidth is redirected to reliability, infrastructure hardening, and pipeline resilience until the rolling 30-day window recovers.
