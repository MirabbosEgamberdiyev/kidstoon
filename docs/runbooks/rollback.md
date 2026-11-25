# Runbook: Immediate Production Rollback

Use this runbook when an ongoing deployment introduces severe regressions, elevated error rates (> 1%), or pipeline rendering failures.

---

## 1. Automated Rollback
If the deployment was initiated by GitHub Actions, Helm's `--atomic` flag automatically executes a rollback if pods fail readiness probes within 15 minutes.

---

## 2. Manual Emergency Rollback (CLI)

### Step 1: Identify Last Stable Revision
```bash
helm history kidstoon-prod -n kidstoon
```
Locate the last revision marked `deployed` with status `superseded`.

### Step 2: Execute Helm Rollback
```bash
# Rollback to revision N
helm rollback kidstoon-prod <REVISION_NUMBER> -n kidstoon --wait --timeout 5m
```

### Step 3: Verify Pod Health
```bash
kubectl get pods -n kidstoon -l app.kubernetes.io/name=kidstoon-studio
kubectl logs -n kidstoon deployment/kidstoon-app --tail=100
curl -sf https://api.kidstoon.uz/actuator/health
```

### Step 4: Post-Mortem & Incident Logging
- Log incident in Telegram Ops channel.
- File post-mortem issue in GitHub tracking root cause before attempting re-deploy.
