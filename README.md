# KidsToon Studio 🎬🎵
### Multi-Tenant Automated Musical Cartoon Generation & Multi-Channel YouTube Publishing SaaS

[![Java 21 LTS](https://img.shields.io/badge/Java-21_LTS-orange.svg)](https://openjdk.org/)
[![Spring Boot 3.3.5](https://img.shields.io/badge/Spring_Boot-3.3.5-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-blue.svg)](https://www.postgresql.org/)
[![RabbitMQ 3.13](https://img.shields.io/badge/RabbitMQ-3.13-orange.svg)](https://www.rabbitmq.com/)
[![Redis 7](https://img.shields.io/badge/Redis-7_Alpine-red.svg)](https://redis.io/)
[![React 18](https://img.shields.io/badge/React-18-61DAFB.svg)](https://react.dev/)
[![Tailwind CSS 3.4](https://img.shields.io/badge/Tailwind-3.4-38B2AC.svg)](https://tailwindcss.com/)
[![YouTube Data API v3](https://img.shields.io/badge/YouTube_API-v3_rev20240909-red.svg)](https://developers.google.com/youtube/v3)
[![License: Proprietary](https://img.shields.io/badge/License-Proprietary-purple.svg)](#)

---

## 1. System Overview & Core Capabilities

**KidsToon Studio** is a cloud-native, multi-tenant B2B SaaS platform engineered for cartoon creators, animation studios, and digital agencies. The platform automates the end-to-end production of culturally enriched, educational musical cartoons for toddlers (ages 2–6) and coordinates automated publishing across branded YouTube channels in multiple languages (Uzbek, English, Russian).

### 🚀 Production Highlights
- **6-Stage Asynchronous Pipeline:**
  1. `SCRIPT`: Rhyming lyrics, BPM, pedagogical structure, and scene prompts via Gemini 1.5 Pro / GPT-4o mini with automatic human review gating (`requiresScriptReview`).
  2. `CHARACTERS`: Visual style consistency enforcement via locked seeds and presets (2D Pastel, 3D Claymation, Papercut, Watercolor).
  3. `MUSIC`: High-fidelity children's musical tracks with melodic vocals via Suno / Udio / Synth engine.
  4. `IMAGES`: Ultra high-resolution scene keyframes via Google Imagen 3 / FLUX.
  5. `CLIPS`: Dynamic motion rendering via Kling AI / Runway Gen-3 with fallback to FFmpeg Ken Burns pan/zoom and Playwright 2D canvas rendering.
  6. `RENDER`: FFmpeg 6.1+ multi-clip composition, reframing (16:9 Landscape, 9:16 Shorts, 1:1 Square), EBU R128 audio loudness normalization (`-14.0 LUFS`, `-1.0 dBTP`), and burned ASS/SRT karaoke subtitles.
- **Multi-Tenant Architecture with PostgreSQL Row-Level Security (RLS):**
  - Complete tenant data isolation across 18 customer tables with `current_setting('app.current_tenant_id')`.
  - S3 / MinIO storage partitioning under `tenants/{tenantId}/...` prefix with runtime ownership enforcement.
- **Dual-Realm Identity & Security:**
  - **Creator Tenant Realm:** Argon2id password hashing, rotating refresh tokens with reuse detection, and RFC 6238 TOTP MFA.
  - **Staff Backoffice Realm:** Impersonation mode with mandatory audit justification reasons and persistent warning banners.
- **Billing, Credits & Payments:**
  - Atomic credit reservations and append-only ledgers (`credit_ledger`) with SHA-256 hash chaining.
  - Integrated with **Payme** (JSON-RPC 2.0 with HMAC-SHA256), **Click** (HTTP POST with MD5), and **Stripe Checkout**.
  - Automated Soliq / OFD fiscalization receipt generation for Uzbekistan compliance.
- **Strict Compliance & Policy Safeguards:**
  - Child safety enforcement (18+ creator-only registration, zero kid personal data collection).
  - Enforced `madeForKids: true` and AI synthetic media disclosures in all YouTube descriptions.
  - DMCA / Copyright takedown management and automated trademark denylist validator.

---

## 2. System Architecture

```mermaid
flowchart TD
    subgraph Clients["Client Applications"]
        UserApp["Creator UI (user-ui)\napp.kidstoon.uz"]
        AdminApp["Staff Backoffice (admin-ui)\nadmin.kidstoon.uz"]
    end

    subgraph Ingress["Ingress & Edge Routing"]
        NginxIngress["Nginx Ingress / Cloudflare\nTLS Termination & Rate Limiting"]
    end

    subgraph CoreBackend["KidsToon Studio Core (Spring Boot 3.3.5)"]
        API["Core API Service\nREST + SSE (api.kidstoon.uz)"]
        Scheduler["Job Scheduler\nShedLock + Outbox Relay"]
        WorkerPool["Render Worker Pods\nFFmpeg 6.1+ & Playwright\n(KEDA Scaled: 2 to 20)"]
    end

    subgraph DataTier["Data & Messaging Tier"]
        DB[("PostgreSQL 16\nRLS + Audit Hash Chaining")]
        Queue["RabbitMQ 3.13\nPriority Queues + DLQ"]
        Cache[("Redis 7 Alpine\nPlan Cache & Token Revocation")]
        Storage[("MinIO / AWS S3\nEncrypted Tenant Assets")]
    end

    subgraph External["External Integrations"]
        YouTubeAPI["YouTube Data API v3\nResumable Chunked Upload"]
        AIProviders["AI Providers\nOpenAI / Gemini / Suno / Imagen"]
        Payments["Payment Gateways\nPayme / Click / Stripe"]
    end

    UserApp -->|HTTPS / JWT| NginxIngress
    AdminApp -->|HTTPS / JWT| NginxIngress
    NginxIngress --> API

    API --> DB
    API --> Queue
    API --> Cache
    API --> Storage

    Scheduler --> DB
    Scheduler --> Queue

    Queue --> WorkerPool
    WorkerPool --> Storage
    WorkerPool --> DB

    API --> Payments
    API --> AIProviders
    WorkerPool --> AIProviders
    API --> YouTubeAPI
```

---

## 3. Local Quickstart Guide

### 3.1 Prerequisites
- **Docker & Docker Compose v2.20+**
- **Java 21 LTS (OpenJDK / Eclipse Temurin)**
- **Node.js 20+ & npm 10+**
- **Maven 3.9+** (or bundled `./mvnw`)

### 3.2 Step-by-Step Setup

1. **Clone the repository:**
   ```bash
   git clone https://github.com/kidstoon/kidstoon-studio.git
   cd kidstoon-studio
   ```

2. **Start supporting infrastructure services:**
   ```bash
   docker compose -f deploy/docker-compose.yml up -d postgres rabbitmq redis minio minio-init mailhog
   ```
   *Services available at:*
   - PostgreSQL: `localhost:5432` (`kidstoon` / `kidstoon_local_dev_password`)
   - RabbitMQ Management: `http://localhost:15672` (`kidstoon` / `kidstoon_local_rabbit_password`)
   - MinIO Console: `http://localhost:9001` (`minio_local_dev_key` / `minio_local_dev_secret`)
   - MailHog UI: `http://localhost:8025`
   - Redis: `localhost:6379` (`kidstoon_local_redis_password`)

3. **Build and test the backend:**
   ```bash
   mvn clean test -o
   ```
   *(All 114 tests pass in ~44 seconds).*

4. **Launch the Spring Boot API:**
   ```bash
   mvn spring-boot:run -pl app
   ```
   *API will start on `http://localhost:8080`. Swagger documentation is available at `http://localhost:8080/swagger-ui.html`.*

5. **Start the User-UI (Creator App):**
   ```bash
   cd user-ui
   npm install
   npm run dev
   ```
   *Available at `http://localhost:3000`.*

6. **Start the Admin-UI (Staff Backoffice):**
   ```bash
   cd ../admin-ui
   npm install
   npm run dev
   ```
   *Available at `http://localhost:3001`.*

---

## 4. Environment Variables Reference

| Environment Variable | Default (Local) | Production Example | Description |
| :--- | :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | `local` | `docker,prod` | Active Spring profile configuration |
| `SERVER_PORT` | `8080` | `8080` | HTTP port for core API |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/kidstoon` | `jdbc:postgresql://pg.internal:5432/kidstoon` | PostgreSQL JDBC connection URL |
| `SPRING_DATASOURCE_USERNAME` | `kidstoon` | `kidstoon_app` | PostgreSQL database user |
| `SPRING_DATASOURCE_PASSWORD` | `kidstoon_local_dev_password` | `[SECRET]` | PostgreSQL database password |
| `SPRING_RABBITMQ_HOST` | `localhost` | `rabbitmq.internal` | RabbitMQ broker host |
| `SPRING_RABBITMQ_PORT` | `5672` | `5672` | RabbitMQ broker AMQP port |
| `SPRING_RABBITMQ_USERNAME` | `kidstoon` | `kidstoon_broker` | RabbitMQ username |
| `SPRING_RABBITMQ_PASSWORD` | `kidstoon_local_rabbit_password` | `[SECRET]` | RabbitMQ password |
| `SPRING_DATA_REDIS_HOST` | `localhost` | `redis.internal` | Redis 7 host |
| `SPRING_DATA_REDIS_PORT` | `6379` | `6379` | Redis port |
| `SPRING_DATA_REDIS_PASSWORD` | `kidstoon_local_redis_password` | `[SECRET]` | Redis authentication password |
| `KIDSTOON_SECURITY_JWT_SECRET` | `local_dev_jwt_secret_signing_key_...` | `[HEX_64_CHARS]` | HMAC-SHA256 secret key for signing JWTs |
| `KIDSTOON_SECURITY_TOKEN_ENCRYPTION_KEY` | `0123456789abcdef0123456789abcdef...` | `[HEX_64_CHARS]` | AES-256-GCM Key Encryption Key (KEK) for token vault |
| `KIDSTOON_SECURITY_TOKEN_ENCRYPTION_KEY_ID` | `local-dev-key-v1` | `prod-kek-2026-v1` | Identifier for active envelope encryption key |
| `KIDSTOON_STORAGE_ENDPOINT` | `http://localhost:9000` | `https://s3.ap-south-1.amazonaws.com` | S3 / MinIO storage endpoint |
| `KIDSTOON_STORAGE_BUCKET` | `kidstoon-assets` | `kidstoon-prod-assets` | Primary S3 storage bucket name |
| `KIDSTOON_STORAGE_ACCESS_KEY` | `minio_local_dev_key` | `[SECRET]` | S3 access key ID |
| `KIDSTOON_STORAGE_SECRET_KEY` | `minio_local_dev_secret` | `[SECRET]` | S3 secret access key |
| `KIDSTOON_AI_OPENAI_API_KEY` | `sk-mock-key` | `sk-proj-...` | OpenAI API key for script generation |
| `KIDSTOON_AI_GEMINI_API_KEY` | `mock-gemini-key` | `AIzaSy...` | Google Gemini API key for fallback LLM |
| `KIDSTOON_AI_SUNO_API_KEY` | `mock-suno-key` | `[SECRET]` | Suno AI API key for music generation |
| `KIDSTOON_PAYMENT_PAYME_SECRET_KEY` | `payme_test_secret` | `[SECRET]` | Payme merchant secret key for HMAC validation |
| `KIDSTOON_PAYMENT_CLICK_SECRET_KEY` | `click_test_secret` | `[SECRET]` | Click service secret key for MD5 checksum validation |
| `KIDSTOON_PAYMENT_STRIPE_API_KEY` | `sk_test_...` | `sk_live_...` | Stripe secret API key for checkout sessions |
| `KIDSTOON_PAYMENT_STRIPE_WEBHOOK_SECRET` | `whsec_...` | `whsec_...` | Stripe webhook signature secret |
| `KIDSTOON_TELEGRAM_BOT_TOKEN` | `mock_bot_token` | `123456:ABC-DEF...` | Telegram bot token for creator notifications |

---

## 5. Deployment Guide

### 5.1 Docker Compose Deployment
Launch the complete 12-service production stack:
```bash
docker compose -f deploy/docker-compose.yml up -d --build
```

### 5.2 Kubernetes & Helm Deployment
Deploy to Kubernetes using Helm:
```bash
# 1. Apply pre-requisite namespace and secrets
kubectl apply -f deploy/k8s/00-namespace.yaml
kubectl apply -f deploy/k8s/02-secrets.yaml

# 2. Deploy Helm release with custom values
helm upgrade --install kidstoon-studio deploy/helm/kidstoon-studio \
  --namespace kidstoon \
  --values deploy/helm/kidstoon-studio/values.yaml \
  --atomic --timeout 10m
```

### 5.3 CI/CD Automation Workflows
Continuous integration and zero-downtime deployment pipelines are managed via GitHub Actions:
- [`.github/workflows/ci.yml`](file:///d:/My-project/kidstoon-studio/.github/workflows/ci.yml): Pull request validation, unit + integration tests with Testcontainers, ArchUnit boundary rules, and frontend typechecking.
- [`.github/workflows/deploy-staging.yml`](file:///d:/My-project/kidstoon-studio/.github/workflows/deploy-staging.yml): Automatic staging deployment on `main` merge.
- [`.github/workflows/deploy-production.yml`](file:///d:/My-project/kidstoon-studio/.github/workflows/deploy-production.yml): Atomic production deployments triggered on version tags (`v*`) with pre-deploy Flyway validation and automatic rollback.

---

## 6. Operations Runbooks & Documentation Index

Comprehensive operations manuals, security procedures, and compliance briefs are maintained in the [`docs/`](file:///d:/My-project/kidstoon-studio/docs/) directory:

### Operations Runbooks (`docs/runbooks/`)
1. [`deploy.md`](file:///d:/My-project/kidstoon-studio/docs/runbooks/deploy.md) — Production deployment protocol and verification steps.
2. [`rollback.md`](file:///d:/My-project/kidstoon-studio/docs/runbooks/rollback.md) — Instant Helm rollback procedure on release failure.
3. [`restore_from_backup.md`](file:///d:/My-project/kidstoon-studio/docs/runbooks/restore_from_backup.md) — PostgreSQL PITR restoration procedure.
4. [`rotate_keys.md`](file:///d:/My-project/kidstoon-studio/docs/runbooks/rotate_keys.md) — Token vault AES-256-GCM key rotation instructions.
5. [`reconnect_channel.md`](file:///d:/My-project/kidstoon-studio/docs/runbooks/reconnect_channel.md) — Handling expired YouTube OAuth tokens.
6. [`quota_exhausted.md`](file:///d:/My-project/kidstoon-studio/docs/runbooks/quota_exhausted.md) — YouTube API 10,000 quota exhaustion protocol.
7. [`provider_outage_failover.md`](file:///d:/My-project/kidstoon-studio/docs/runbooks/provider_outage_failover.md) — Upstream AI provider failover matrix.
8. [`payment_reconciliation.md`](file:///d:/My-project/kidstoon-studio/docs/runbooks/payment_reconciliation.md) — Payme, Click, and Stripe settlement reconciliation.
9. [`incident_response.md`](file:///d:/My-project/kidstoon-studio/docs/runbooks/incident_response.md) — Severity definitions and incident escalation.
10. [`oncall_checklist.md`](file:///d:/My-project/kidstoon-studio/docs/runbooks/oncall_checklist.md) — Daily engineer checklist and shift handover.

### Architectural & Compliance Specifications
- [`docs/RELEASE_CHECKLIST.md`](file:///d:/My-project/kidstoon-studio/docs/RELEASE_CHECKLIST.md) — Master requirement-to-test verification matrix.
- [`docs/PERFORMANCE.md`](file:///d:/My-project/kidstoon-studio/docs/PERFORMANCE.md) — k6 load testing benchmarks, tuning, and cost margins.
- [`docs/SLO.md`](file:///d:/My-project/kidstoon-studio/docs/SLO.md) — Formal Service Level Objectives and burn rate alerting policies.
- [`docs/DISASTER_RECOVERY.md`](file:///d:/My-project/kidstoon-studio/docs/DISASTER_RECOVERY.md) — RPO (<= 15 min), RTO (<= 4 h), and failover procedures.
- [`docs/MIGRATIONS.md`](file:///d:/My-project/kidstoon-studio/docs/MIGRATIONS.md) — Zero-downtime expand/contract database migration protocol.
- [`docs/SECURITY.md`](file:///d:/My-project/kidstoon-studio/docs/SECURITY.md) — OWASP ASVS Level 2 implementation details and threat model.
- [`docs/GOOGLE_VERIFICATION.md`](file:///d:/My-project/kidstoon-studio/docs/GOOGLE_VERIFICATION.md) — Google Trust & Safety verification package.
- [`docs/COMPLIANCE_UZBEKISTAN.md`](file:///d:/My-project/kidstoon-studio/docs/COMPLIANCE_UZBEKISTAN.md) — Personal Data Law (ZRU-547) localization analysis.
- [`docs/FISCALIZATION_UZBEKISTAN.md`](file:///d:/My-project/kidstoon-studio/docs/FISCALIZATION_UZBEKISTAN.md) — Soliq / OFD tax receipt fiscalization specification.
