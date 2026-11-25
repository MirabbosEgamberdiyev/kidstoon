# Runbook: Key Rotation (AES-256-GCM Envelope Encryption)

This runbook guides operators through scheduled or emergency rotation of the Key Encryption Key (KEK).

---

## 1. Overview
The platform uses multi-version envelope encryption (`enc:v1:...`, `enc:v2:...`) implemented in `AesGcmEnvelopeEncryptionService.java`. Old secrets remain decryptable while new tokens are encrypted using the active primary key.

---

## 2. Rotation Steps

### Step 1: Generate New 256-bit Hex Key
```bash
openssl rand -hex 32
# Output: a1b2c3d4e5f6... (64 hex characters)
```

### Step 2: Update Kubernetes Secret
Update `kidstoon-secrets` in Kubernetes:
```bash
kubectl patch secret kidstoon-secrets -n kidstoon -p '{
  "data": {
    "TOKEN_ENCRYPTION_KEY": "'$(echo -n "NEW_HEX_KEY" | base64)'",
    "TOKEN_ENCRYPTION_KEY_ID": "'$(echo -n "v2" | base64)'",
    "TOKEN_ENCRYPTION_OLD_KEYS": "'$(echo -n "v1:OLD_HEX_KEY" | base64)'"
  }
}'
```

### Step 3: Trigger Rolling Restart
```bash
kubectl rollout restart deployment/kidstoon-app -n kidstoon
kubectl rollout status deployment/kidstoon-app -n kidstoon
```

### Step 4: Re-encrypt Stored Tokens (Optional Background Batch)
Execute the re-encryption utility or background job to migrate all `enc:v1:...` records to `enc:v2:...`:
```bash
curl -X POST https://api.kidstoon.uz/actuator/key-rotation/reencrypt \
  -H "Authorization: Bearer $STAFF_TOKEN"
```
