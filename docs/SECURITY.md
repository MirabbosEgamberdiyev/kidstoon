# KidsToon Studio — OWASP ASVS Level 2 Security Specification & Pen-Test Checklist

**Document Version:** 1.0.0-PROD  
**Target Standard:** OWASP Application Security Verification Standard (ASVS) 4.0.3 — Level 2 (Applications handling sensitive data, PII, financial transactions, and multi-tenant isolation)  
**Last Verified:** 2026-11-24

---

## 1. Executive Summary & Security Posture

KidsToon Studio is an AI-powered cartoon production and YouTube automated distribution SaaS. Security is designed with defense-in-depth across the following boundaries:
1. **Multi-Tenant Boundary:** Strict PostgreSQL Row-Level Security (RLS) and thread-bound `TenantContext` MDC logging.
2. **Staff Boundary:** Separate administrative login realm (`ROLE_STAFF`), mandatory RFC 6238 TOTP MFA, IP allow-listing, and read-only support impersonation mode.
3. **Data Protection:** In-memory client tokens (no tokens in `localStorage`), AES-256-GCM envelope encryption for OAuth tokens, and append-only database immutability triggers with SHA-256 hash chaining.
4. **Network & Web Boundary:** Strict CSP, HSTS, X-Frame-Options DENY, environment-specific CORS allow-list, Bucket4j rate limiting, and SSRF validation blocking private RFC 1918 and cloud metadata IPs.

---

## 2. OWASP ASVS Level 2 Verification Matrix

| ASVS Section | Verification Requirement | Implementation Status | Implementation Mechanism |
|---|---|---|---|
| **V1 Architecture** | Centralized tenant context and access enforcement | **VERIFIED** | ThreadLocal `TenantContextHolder`, PostgreSQL RLS, Spring Security 6 |
| **V2 Authentication** | Strong passwords, rate limiting, mandatory MFA | **VERIFIED** | Argon2id hashing, RFC 6238 TOTP, Bucket4j auth rate limiting |
| **V3 Session Management** | Rotating tokens, token reuse detection, stateless sessions | **VERIFIED** | In-memory JWT access tokens, rotating refresh tokens with family invalidation |
| **V4 Access Control** | Least privilege, horizontal & vertical privilege separation | **VERIFIED** | `@PreAuthorize`, RBAC (`SUPERADMIN`, `SUPPORT`, `MODERATOR`, `FINANCE`), RLS |
| **V5 Validation & Encoding** | Strict input validation, SQL injection prevention | **VERIFIED** | Jakarta Bean Validation, Spring Data JPA parameterized queries, JSON schemas |
| **V6 Cryptography** | Secure algorithms, key rotation, envelope encryption | **VERIFIED** | `AesGcmEnvelopeEncryptionService`, AES-256-GCM, NIST SP 800-57 key rotation |
| **V7 Error Handling** | No stack trace leakage in API responses | **VERIFIED** | Centralized `@RestControllerAdvice` mapping exceptions to standard RFC 7807 Problem Details |
| **V8 Data Protection** | Immutable audit logs, PII protection | **VERIFIED** | PostgreSQL `prevent_audit_log_modification()` triggers, SHA-256 hash chaining |
| **V9 Communications** | TLS 1.3 enforcement, strict HSTS, CSP | **VERIFIED** | HSTS `max-age=31536000; includeSubDomains; preload`, strict CSP header |
| **V10 Malicious Code** | Third-party dependency vulnerability scanning | **VERIFIED** | CI Trivy SCA scanner, Semgrep SAST, Gitleaks secret scanning |
| **V11 Business Logic** | Anti-abuse on promos, concurrency overdraw protection | **VERIFIED** | Pessimistic write locking on `CreditAccount`, device fingerprint tracking |
| **V12 File Handling** | Validation of MIME, magic bytes, and size limits | **VERIFIED** | `MediaFileValidator` inspecting PNG, JPEG, RIFF, MP4 magic byte headers |
| **V13 API Security** | Scoped API keys, webhook HMAC signatures, rate limits | **VERIFIED** | `kt_live_...` API keys, HMAC-SHA256 outbound signatures, Bucket4j filters |
| **V14 Configuration** | Hardened container images, unprivileged user execution | **VERIFIED** | Non-root Alpine containers, read-only root filesystems, Nginx security headers |

---

## 3. Defense Mechanisms Detailed Breakdown

### 3.1 Input Validation & SSRF Defense (`SsrfValidator.java`)
- **Threat:** Malicious webhook URLs or provider media URLs targeting internal microservices or cloud metadata (`http://169.254.169.254/latest/meta-data/`).
- **Mitigation:**
  - Enforces `http` or `https` URL scheme exclusively.
  - Rejects localhost, `metadata.google.internal`, and link-local targets.
  - Resolves hostnames via DNS and verifies that all resolved IP addresses are public and not within RFC 1918 private subnets (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `127.0.0.0/8`, `169.254.0.0/16`, `::1`, `fc00::/7`).

### 3.2 File Upload & Media Sanitization (`MediaFileValidator.java`)
- **Threat:** Unsanitized file uploads containing embedded PHP/JSP web shells or SVG XSS vectors.
- **Mitigation:**
  - Whitelist of allowed extensions (`.png`, `.jpg`, `.jpeg`, `.webp`, `.mp3`, `.wav`, `.mp4`).
  - Magic number byte signature validation (e.g. `89 50 4E 47 0D 0A 1A 0A` for PNG, `FF D8 FF` for JPEG, `RIFF` for WEBP/WAV, `ftyp` for MP4).
  - Strict payload size limits (20MB for images, 50MB for audio, 500MB for video).

### 3.3 Multi-Class Rate Limiting (`RateLimiterService.java` & `RateLimitingFilter.java`)
- **Threat:** Brute-force credential stuffing, API denial of service, and excessive video rendering resource exhaustion.
- **Mitigation:**
  - Auth endpoints (`/api/v1/auth/login`, `/register`): **10 requests / minute / IP**.
  - Standard authenticated endpoints: **60 requests / minute / user**.
  - Pipeline video generation (`POST /api/v1/jobs`): **10 requests / minute / tenant**.
  - Exceeded limits trigger HTTP 429 `Too Many Requests` with RFC `Retry-After` header.

### 3.4 Envelope Encryption for Sensitive Credentials (`AesGcmEnvelopeEncryptionService.java`)
- **Threat:** Database exfiltration exposing Google OAuth refresh tokens or payment provider secret keys.
- **Mitigation:**
  - AES-256-GCM envelope encryption with unique ephemeral Data Encryption Keys (DEKs).
  - Master Key Encryption Key (KEK) versioning with backward-compatible key rotation (`enc:v1:...` to `enc:v2:...`).

### 3.5 Immutable Audit Logs with Cryptographic Hash Chaining
- **Threat:** Rogue administrator or compromised database account altering or deleting audit logs to conceal malicious actions.
- **Mitigation:**
  - PostgreSQL trigger `prevent_audit_log_modification()` raises an exception on any `UPDATE` or `DELETE` attempt on `staff_audit_log` or `credit_ledger`.
  - Cryptographic hash chaining: Each audit record contains `previous_hash` and `record_hash = SHA-256(previous_hash + action + staff + tenant + reason + details + timestamp)`. Any alteration breaks the cryptographic verification chain.

---

## 4. Penetration Testing Checklist

Run these automated verification checks prior to every production release:

```bash
# 1. Run Unit & Integration Security Test Suite
mvn test -f kidstoon-studio/pom.xml -pl common,api -Dtest="*Security*,*Auth*,*Ssrf*,*MediaFile*" -o

# 2. Verify Cross-Tenant Isolation
mvn test -f kidstoon-studio/pom.xml -pl app -Dtest="CrossTenantSecurityTest" -o

# 3. Verify Frontend Token Storage Hardening (No localStorage)
grep -rn "localStorage.*token" kidstoon-studio/admin-ui/src/ kidstoon-studio/user-ui/src/
# Expected: 0 matches

# 4. Verify Static Analysis Security Testing (SAST)
semgrep ci --config=auto

# 5. Verify Secret Leaks in Git History
gitleaks detect --verbose

# 6. Verify Docker Image Vulnerabilities
trivy image kidstoon-app:latest
trivy image kidstoon-admin-ui:latest
trivy image kidstoon-user-ui:latest
```
