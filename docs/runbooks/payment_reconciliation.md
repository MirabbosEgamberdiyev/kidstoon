# Runbook: Payment Gateway Reconciliation (Payme, Click, Stripe)

This runbook guides finance and operations engineers through diagnosing and resolving payment state discrepancies.

---

## 1. Discrepancy Types
1. **Webhook Dropped / Network Timeout:** Customer's card was debited by Payme or Click, but the webhook failed to deliver to KidsToon Studio. Order remains `PENDING`.
2. **Double Webhook Callback:** Provider sent duplicate `PerformTransaction` callback.
3. **Bad Signature / Authorization Error:** Provider secret mismatch or IP spoofing attempt.

---

## 2. Operator Resolution Steps

### Step 1: Query Provider Portal
Log in to merchant dashboard:
- [Payme Business Portal](https://business.payme.uz)
- [Click Merchant Cabinet](https://merchant.click.uz)
- [Stripe Dashboard](https://dashboard.stripe.com)

Locate the transaction by external transaction ID or customer phone number. Verify that status is `SUCCESS`.

### Step 2: Query KidsToon Payment Records
```bash
curl -H "Authorization: Bearer $STAFF_TOKEN" \
  "https://api.kidstoon.uz/api/v1/staff/billing/payments?externalTxId=12345678"
```

### Step 3: Trigger Manual Credit Settlement
If the payment succeeded at the gateway but credits were not credited:
```bash
curl -X POST https://api.kidstoon.uz/api/v1/staff/billing/adjust-credits \
  -H "Authorization: Bearer $STAFF_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "tenantId": "c4d5e6f7-...",
    "creditsDelta": 500,
    "reason": "Manual reconciliation for Payme transaction 12345678"
  }'
```
This writes an immutable entry into `credit_ledger` with SHA-256 hash chaining and logs the staff action in `staff_audit_log`.
