# Uzbekistan Personal Data Law (ZRU-547) & Universal Data Subject Rights Compliance Architecture

This document outlines the legal compliance framework, technical architecture, and implementation details for **KidsToon Studio** under the **Law of the Republic of Uzbekistan "On Personal Data"** (*"Shaxsiy ma'lumotlar to'g'risida"gi O'zbekiston Respublikasining Qonuni*, No. ZRU-547 of July 2, 2019, as amended by Law No. ZRU-666 of January 14, 2021), alongside universal GDPR-style data subject protections.

---

## 1. Regulatory Framework & Key Statutory Requirements

### 1.1 Article 27-1: Mandatory Data Localisation for Citizens' Personal Data
Law No. ZRU-666 introduced Article 27-1 into Law No. ZRU-547, which establishes:
> *"The owner and (or) operator when processing personal data of citizens of the Republic of Uzbekistan using information technologies, including the worldwide information network Internet, is obliged to ensure their collection, systematization and storage in databases of personal data physically located on the territory of the Republic of Uzbekistan and registered in the State Register of Personal Data Databases."*

**Implications for KidsToon Studio:**
1. All databases containing personal data of Uzbek citizens (names, emails, telephone numbers, IP addresses, payment orders, authentication credentials) must be physically housed in server facilities located inside the territory of the Republic of Uzbekistan.
2. The database must be registered in the **State Register of Personal Data Databases** maintained by **Uzkomnazorat** (*Axborotlashtirish va telekommunikatsiyalar sohasida nazorat bo'yicha davlat inspeksiyasi*).

### 1.2 Article 15: Cross-Border Transfer of Personal Data
Cross-border transfer of personal data is permitted when:
1. The destination country ensures adequate protection of rights of personal data subjects (or standard contractual clauses and explicit user consent are in place).
2. The data subject has given voluntary and informed consent during onboarding.
3. Crucially, cross-border transfer can only take place **after** the data has been collected and stored in the primary database located inside Uzbekistan (Article 27-1).

### 1.3 Article 20: Information Security & Protection Measures
The operator must take technical and organizational measures to protect personal data from unlawful access, destruction, modification, blocking, copying, and dissemination, in accordance with Cabinet of Ministers Resolution No. 570.

---

## 2. Technical Deployment Architecture

To ensure strict compliance with Article 27-1 while maintaining the scalability of high-performance AI GPU pipelines, KidsToon Studio uses a **Hybrid In-Country Primary Architecture**:

```
                                  [Uzbekistan Tier III Datacenter]
                                         (Tashkent, UZ)
                                 +------------------------------+
                                 |  Primary API Cluster         |
                                 |  - Spring Boot API Nodes     |
                                 |  - Auth & Identity Realm     |
                                 |  - RateLimiter (Bucket4j)    |
                                 +--------------+---------------+
                                                |
                                                v
                                 +------------------------------+
                                 |  Primary PostgreSQL HA       |
                                 |  - user_account              |
                                 |  - tenant                    |
                                 |  - payment_order             |
                                 |  - credit_ledger (Immutable) |
                                 |  - staff_audit_log (Chain)   |
                                 +--------------+---------------+
                                                |
                       Pre-signed URLs only     | (Zero PII transferred)
                                                v
                          +------------------------------------+
                          | Stateless Cloud Render Compute     |
                          | - FFmpeg Worker Nodes              |
                          | - Audio Synthesizers (TTS)         |
                          | - Animation Pipeline (Stateless)   |
                          +------------------------------------+
```

### Key Architectural Safeguards:
1. **Primary Database Colocation:** The authoritative database holding user identities, financial records, and credentials resides in a certified Tier III datacenter in Tashkent (e.g., Uztelecom, Datacenter.uz, East Telecom, or RealCloud).
2. **Stateless Render Workers:** Heavy video rendering nodes receive only cryptographic pre-signed S3 URLs and temporary task tokens. No user PII or long-term identity data is transmitted or retained in rendering compute nodes.
3. **Database Immutability & Encryption:** Financial ledgers (`credit_ledger`) and audit trails (`staff_audit_log`) use PostgreSQL immutability triggers and SHA-256 cryptographic hash chaining. OAuth refresh tokens are encrypted at rest using AES-256-GCM envelope encryption.

---

## 3. Child Safety & COPPA Exemption Architecture

KidsToon Studio generates children's musical cartoons, but operates under a **Strict Creator-Only Registration Policy**:
- **Creators Must Be 18+:** Every user registering on the platform must affirmatively confirm they are at least 18 years old (`age_confirmed_18_plus = true`).
- **Minors May Not Register:** Accounts for children under 18 are rejected during signup with `ErrorCode.VALIDATION_FAILED`.
- **Zero Child PII Collected:** Kids are audience viewers on YouTube, not platform users. The platform does not collect, process, or store names, dates of birth, photos, or voice recordings of children.
- **YouTube Made-for-Kids Disclosure:** Every video distributed through the platform is automatically declared with `selfDeclaredMadeForKids: true`, disabling targeted ads, comments, and notifications in accordance with COPPA and YouTube policies.

---

## 4. Universal Data Subject Rights Implementation

The platform exposes standardized endpoints fulfilling both Uzbekistan Law No. ZRU-547 and GDPR requirements:

### 4.1 Right to Access & Data Portability (`GET /api/v1/compliance/export`)
- **Controller:** [`ComplianceController.java`](file:///d:/My-project/kidstoon-studio/api/src/main/java/uz/kidstoon/api/controller/ComplianceController.java)
- **Method:** `GET /api/v1/compliance/export`
- **Output:** Machine-readable JSON download (`kidstoon-data-export-{userId}.json`) containing:
  - User profile attributes and authentication timestamps
  - Tenant details and subscription tier
  - Connected YouTube channels
  - Complete history of video creation jobs
  - Invoices and payment transaction records
  - Credit ledger transactions and balance history
  - User-associated audit logs

### 4.2 Right to Erasure / "Right to be Forgotten" (`DELETE /api/v1/compliance/account`)
- **Controller:** [`ComplianceController.java`](file:///d:/My-project/kidstoon-studio/api/src/main/java/uz/kidstoon/api/controller/ComplianceController.java)
- **Method:** `DELETE /api/v1/compliance/account`
- **Payload:** `{"confirmation": "DELETE"}`
- **Execution Workflow:**
  1. Immediately revokes connected Google OAuth tokens via `https://oauth2.googleapis.com/revoke` and purges token entities from the vault.
  2. Anonymizes user PII in `user_account`:
     - Email replaced with `deleted_{userId}@deleted.kidstoon.uz`
     - Display name replaced with `Deleted User`
     - Phone and personal details set to `NULL`
     - User status marked `DELETED`
  3. Tenant status marked `SUSPENDED`.
  4. Records immutable compliance audit entry (`ACCOUNT_RIGHT_TO_ERASURE`) with hash chaining.

---

## 5. Regulatory Filing Checklist for Launch

Before public commercial operations in Uzbekistan, the following administrative steps are required:
- [ ] Submit database registration application to Uzkomnazorat for inclusion in the State Register of Personal Data Databases.
- [ ] Publish Uzbek and Russian language Privacy Policy and User Agreements with references to Law No. ZRU-547.
- [ ] Sign SLA with in-country datacenter host ensuring 99.9% uptime and physical security access controls.
- [ ] Appoint a designated Data Protection Officer (DPO) / Information Security Lead.
