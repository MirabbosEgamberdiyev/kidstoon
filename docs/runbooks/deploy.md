# Runbook: Production Deployment

This runbook describes the procedure for deploying a new version of KidsToon Studio to production.

---

## Prerequisites
- [ ] PR merged to `main` with all CI tests passing.
- [ ] Release tag created (`git tag v1.x.x && git push origin v1.x.x`).
- [ ] Database migrations reviewed according to `docs/MIGRATIONS.md` (zero-downtime expand/contract).
- [ ] Production environment approval granted in GitHub Actions.

---

## Automated Deployment Workflow

1. **Trigger:** Pushing tag `v*` initiates `.github/workflows/deploy-production.yml`.
2. **Pre-Deploy Validation:** Pre-deploy Flyway migration runs as a Kubernetes Job (`05-migration-job.yaml`).
3. **Rolling Upgrade:** Helm applies the new image tag with rolling updates:
   ```bash
   helm upgrade --install kidstoon-prod deploy/helm/kidstoon-studio \
     --namespace kidstoon \
     --set app.image.tag=v1.x.x \
     --set renderWorker.image.tag=v1.x.x \
     --set userUi.image.tag=v1.x.x \
     --set adminUi.image.tag=v1.x.x \
     --atomic --timeout 15m
   ```
4. **Verification:**
   - Monitor pod rollout: `kubectl rollout status deployment/kidstoon-app -n kidstoon`
   - Test readiness probe: `curl -sf https://api.kidstoon.uz/actuator/health/readiness`
   - Inspect error rates in Grafana dashboard (`https://grafana.kidstoon.uz`).
