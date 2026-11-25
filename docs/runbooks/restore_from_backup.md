# Runbook: Restore Database from Backup

This runbook covers restoring the production PostgreSQL database from continuous archives or full snapshots.

---

## 1. Point-in-Time Recovery (PITR) via pgBackRest

### Step 1: Scale Down Writing Services
To prevent concurrent writes during recovery:
```bash
kubectl scale deployment/kidstoon-app --replicas=0 -n kidstoon
kubectl scale deployment/kidstoon-render-worker --replicas=0 -n kidstoon
```

### Step 2: Stop PostgreSQL Instance
```bash
pg_ctl -D /var/lib/postgresql/data stop
```

### Step 3: Execute Restore to Target Timestamp
```bash
# Example: Restore to state at 10:15:00 UTC
pgbackrest --stanza=kidstoon \
  --type=time \
  "--target=2026-11-24 10:15:00+00" \
  --target-action=promote \
  restore
```

### Step 4: Start Database & Verify Integrity
```bash
pg_ctl -D /var/lib/postgresql/data start
psql -U kidstoon -d kidstoon -c "SELECT COUNT(*) FROM user_account; SELECT COUNT(*) FROM credit_ledger;"
```

### Step 5: Restore Application Services
```bash
kubectl scale deployment/kidstoon-app --replicas=2 -n kidstoon
kubectl scale deployment/kidstoon-render-worker --replicas=2 -n kidstoon
kubectl rollout status deployment/kidstoon-app -n kidstoon
```
