# Runbook: Daily On-Call Engineer Checklist

This checklist is completed by the active on-call engineer at the start of each daily shift (09:00 Tashkent time / 04:00 UTC).

---

## 1. Morning Shift Inspection (15 Minutes)

- [ ] **Grafana Health Overview:** Inspect `https://grafana.kidstoon.uz`
  - Verify API availability is >= 99.9% over the past 24 hours.
  - Verify p95 read latency is < 300ms.
  - Confirm HTTP 5xx error rate is below 0.1%.
- [ ] **Render Pipeline Queues:**
  - Check RabbitMQ management console (`https://rabbitmq.kidstoon.uz`).
  - Confirm Dead Letter Queue (`q.render.dlq`) count is **0**.
  - Check active render queue length (`q.render.jobs`).
- [ ] **Stuck Jobs Watchdog:**
  - Query API for jobs stuck in non-terminal states > 30 minutes:
    `GET /api/v1/staff/jobs?status=RUNNING&stuckOnly=true`
- [ ] **YouTube API Quotas:**
  - Verify current quota consumption vs daily Pacific reset.
  - Check for any channels marked `NEEDS_RECONNECT`.
- [ ] **Payment Webhook Errors:**
  - Inspect Payme, Click, and Stripe error counters.
  - Check for un-reconciled orders in `staff/billing/payments`.
- [ ] **Automated Backups:**
  - Verify PostgreSQL WAL archiving and overnight backup snapshot completed successfully.
- [ ] **SSL / TLS Certificates:**
  - Verify cert-manager certificate expiry > 30 days.

---

## 2. Shift Handover Protocol
At 09:00 the following morning:
1. Summarize open alerts or unresolved incidents in `#ops-oncall` Telegram channel.
2. Note any temporary feature flags, provider overrides, or maintenance windows.
3. Formally hand over on-call rotation to incoming engineer.
