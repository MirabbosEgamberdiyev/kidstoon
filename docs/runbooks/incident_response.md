# Runbook: Incident Response & Severity Matrix

This runbook defines the incident response workflow, role assignments, severity classifications, and communication templates for production incidents at KidsToon Studio.

---

## 1. Severity Classifications

| Severity | Definition | Target Response (MTTA) | Target Resolution (MTTR) | Notification Scope |
| :--- | :--- | :--- | :--- | :--- |
| **P1 - Critical** | Total platform outage, payment processing down, database corruption, security breach. | **< 15 minutes** | **< 2 hours** | Execs, On-Call Engineer, All Staff, Public Status Page |
| **P2 - Major** | Video rendering completely halted, YouTube quota exhausted, primary AI provider down with fallback degraded. | **< 30 minutes** | **< 4 hours** | On-Call Engineer, Platform Team, Telegram Alert Channel |
| **P3 - Minor** | Single non-critical feature impaired (e.g. analytics graphs delayed, non-blocking UI glitch). | **< 2 hours** | **< 24 hours** | Platform Team |
| **P4 - Low** | Minor cosmetic defect, non-urgent documentation discrepancy. | **< 1 business day** | Next Sprint | Bug Backlog |

---

## 2. Incident Response Workflow

```
[Detect Alert] --> [Acknowledge & Declare] --> [Assemble War Room] --> [Mitigate / Rollback] --> [Communicate] --> [Post-Mortem]
```

### Roles:
- **Incident Commander (IC):** Drives mitigation, assigns tasks, enforces timeboxes.
- **Operations Lead (Ops):** Executes CLI diagnostics, rollbacks, and infrastructure scaling.
- **Communications Lead:** Posts updates on `status.kidstoon.uz` and communicates with support.

---

## 3. Communication Templates

### Public Status Page Initial Update (P1/P2):
> **Investigating - Video Generation Degradation**
> We are currently investigating an issue affecting video rendering and distribution pipelines. Creators may experience delayed video processing. Our engineering team is actively investigating the root cause. Next update in 30 minutes.

### Resolution Update:
> **Resolved - Video Generation Fully Operational**
> The issue affecting video rendering has been fully resolved. All queued jobs have resumed processing normally. We apologize for any inconvenience caused.
