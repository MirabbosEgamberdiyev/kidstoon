# KidsToon Studio — Cryptographic Key Rotation & Secret Management Procedure

**Target Level:** OWASP ASVS Level 2 (Category V6: Cryptography, V8: Data Protection)  
**Standard:** NIST SP 800-57 Part 1 Rev. 5 (Recommendation for Key Management)

---

## 1. Key Hierarchy & Envelope Encryption

KidsToon Studio employs a two-tier key hierarchy to safeguard sensitive secrets (e.g. YouTube OAuth 2.0 refresh tokens, payment gateway API keys, and webhook signing secrets):

```
+--------------------------------------------------------------------+
| Root Key / Key Encryption Key (KEK)                               |
| Stored in HashiCorp Vault / Cloud KMS / Environment Secrets        |
| Versioned: 'v1', 'v2', ...                                         |
+--------------------------------------------------------------------+
                                  |
               Wraps / Decrypts  | (AES-256-GCM)
                                  v
+--------------------------------------------------------------------+
| Ephemeral Data Encryption Key (DEK)                                |
| 256-bit AES key generated uniquely per secret record               |
+--------------------------------------------------------------------+
                                  |
              Encrypts Plaintext | (AES-256-GCM, 128-bit tag, 12B IV)
                                  v
+--------------------------------------------------------------------+
| Stored Envelope:                                                   |
| enc:<keyId>:<base64(kekIv)>:<base64(wrappedDek)>:<base64(dataIv)>: |
| <base64(ciphertext)>                                               |
+--------------------------------------------------------------------+
```

---

## 2. Key Rotation Schedule & Triggers

1. **Scheduled Rotation:** Every 90 days for Root Key Encryption Keys (KEK).
2. **Emergency Rotation:** Immediate execution upon:
   - Suspected compromise of environment variables or secrets store.
   - Departure of an operations or engineering staff member with root access.
   - Security incident or detected anomaly.

---

## 3. Step-by-Step Key Rotation Runbook

### Step 1: Generate New Key Encryption Key (KEK v2)
Generate a cryptographically secure 256-bit (32-byte) key encoded in Base64:
```bash
openssl rand -base64 32
```
Example output: `9xK2u...mQ5=`.

### Step 2: Register New Key in Secret Store / Environment
Configure the target deployment environment with the new key version while retaining previous key versions for seamless decryption:
```env
KIDSTOON_ACTIVE_KEY_ID=v2
KIDSTOON_MASTER_KEY_V2=9xK2u...mQ5=
KIDSTOON_MASTER_KEY_V1=previous_base64_key...
```

### Step 3: Deploy Application
`AesGcmEnvelopeEncryptionService` reads `KIDSTOON_ACTIVE_KEY_ID`:
- All **new** records will be encrypted using `v2`.
- Existing `v1` envelopes remain decryptable because `v1` KEK is registered in `kekStore`.

### Step 4: Background Re-Encryption Job (Zero Downtime)
Execute the batch re-encryption script or endpoint:
```bash
curl -X POST https://api.kidstoon.uz/api/v1/staff/security/re-encrypt-tokens \
  -H "Authorization: Bearer <STAFF_JWT>"
```
The service identifies records where `service.isRotatedKey(envelope) == true`, decrypts with `v1`, re-encrypts with `v2`, and saves the updated envelope back to PostgreSQL.

### Step 5: Retire Previous Key Version
Once all records in the database have their envelope prefix updated to `enc:v2:...`, safely remove `KIDSTOON_MASTER_KEY_V1` from the secrets manager.

---

## 4. Verification & Auditing
- Every key rotation operation must be recorded in `staff_audit_log` with an immutable SHA-256 cryptographic chaining hash.
- Run `AesGcmEnvelopeEncryptionServiceTest` to verify backward compatibility across key versions.
