# Disaster Recovery (DR) Plan & Business Continuity Architecture

This document outlines the Disaster Recovery (DR) targets, data protection architecture, failover procedures, and drill protocols for **KidsToon Studio**.

---

## 1. Disaster Recovery Targets

| Metric | Target | Description |
| :--- | :--- | :--- |
| **RPO (Recovery Point Objective)** | **<= 15 minutes** | Maximum allowable data loss during a catastrophic outage. Satisfied via PostgreSQL continuous WAL archiving. |
| **RTO (Recovery Time Objective)** | **<= 4 hours** | Maximum time permitted to restore production services in a secondary datacenter facility. |

---

## 2. Backup Strategy & Frequency

### 2.1 Relational Database (PostgreSQL)
- **Continuous Archiving (WAL Streaming):** Write-Ahead Logs (WAL) are streamed continuously to redundant S3-compatible cold storage (`kidstoon-backups-wal`).
- **Daily Full Backups:** Automated full physical snapshots taken daily at 02:00 UTC using `pgBackRest` / `WAL-G`.
- **Retention:** Full backups retained for 30 days; monthly snapshots retained for 1 year.

### 2.2 Object Storage (MinIO / S3)
- **Asset Buckets (`kidstoon-assets`):** Two-way active-passive bucket replication between Tashkent Primary DC and secondary DR storage facility.
- **Temporary Renders (`/scratch`):** Excluded from replication; ephemeral assets can be regenerated from scripts if lost.

### 2.3 Secret Vault & Key Encryption Keys
- Key Encryption Keys (KEK) and configuration secrets are exported as encrypted backups using GPG and stored offline in hardware security tokens (YubiKeys) held by designated key custodians.

---

## 3. Disaster Recovery Execution Runbook (Step-by-Step)

In the event of total datacenter loss or cluster unrecoverability:

```
[Declare Incident] --> [Provision DR K8s] --> [Restore PostgreSQL PITR] --> [Deploy Helm Charts] --> [Verify Health & DNS Switch]
```

### Step 1: Incident Declaration
The Incident Commander declares a **P1 Catastrophic Event** and notifies executive leadership and on-call engineers via Telegram emergency channel.

### Step 2: Provision Secondary Infrastructure
Deploy the Kubernetes cluster in the DR region (or activate standing warm standby cluster):
```bash
kubectl config use-context kidstoon-dr-cluster
kubectl create namespace kidstoon
```

### Step 3: Restore Database via Point-in-Time Recovery (PITR)
Restore PostgreSQL to the latest consistent transaction within 15 minutes of outage:
```bash
pgbackrest --stanza=kidstoon --type=time "--target=2026-11-24 11:45:00+00" restore
```

### Step 4: Deploy Workloads via Helm
```bash
helm upgrade --install kidstoon-prod deploy/helm/kidstoon-studio \
  --namespace kidstoon \
  -f deploy/helm/kidstoon-studio/values-production.yaml \
  --set global.environment=dr-production \
  --atomic --timeout 15m
```

### Step 5: Health Verification & DNS Cutover
1. Verify API liveness: `curl -sf https://dr-api.kidstoon.uz/actuator/health`
2. Update Cloudflare / DNS records: Point `app.kidstoon.uz`, `admin.kidstoon.uz`, and `api.kidstoon.uz` to DR ingress IPs.
3. Post incident status update on `status.kidstoon.uz`.

---

## 4. Quarterly DR Drill Protocol

To ensure operational readiness, the platform team executes a simulated DR drill every 90 days:
1. **Scope:** Spin up an isolated DR environment, perform PITR restore from real production WAL archives, deploy application pods, and execute end-to-end video creation pipeline tests.
2. **Success Criteria:** RTO under 4 hours, zero missing financial ledger records, all 11 backend modules passing health checks.
3. **Audit Log:** Completed drill reports are signed and archived in `docs/audits/dr_drills/`.
