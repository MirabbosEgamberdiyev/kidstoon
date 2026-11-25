# KidsToon Studio — 360° Arxitektura va Xavfsizlik Auditi

**Sana:** 2026-11-25 · **Usul:** faqat o'qish (read-only) statik kod tahlili, kod ishga tushirilmagan
**Qamrov:** 10 ta Maven moduli (332 Java fayl), `user-ui` + `admin-ui` (74 TS/TSX), 11 Flyway migratsiya, docker-compose, k8s, Helm, 4 GitHub workflow, Prometheus/Grafana.

> **Remediation holati (yangilandi):** ✅ — tuzatilgan va testlar bilan tasdiqlangan (Stage 1–9) · ⏳ — qisman tuzatilgan (qolgan qismi keyingi bosqichlarda) · ❌ — hali ochiq (keyingi bosqichlar)

> **Promptdagi taxminlarga tuzatish:** Loyihada `core` va `render-worker` modullari yo'q — haqiqiy modullar: `common, domain, storage, providers, pipeline, render, youtube, scheduler, api, app`. Render worker **Node/Remotion emas**, Java + statik FFmpeg 6.1 (Playwright Java fallback bilan). Docker-compose'dagi Redis va MailHog kod tomonidan **umuman ishlatilmaydi**.

---

## 1. Executive Summary

**Arxitektura barqarorligi balli: 3 / 10** (poydevor — 7/10, hozirgi ishlab chiqarishga tayyorlik — 2/10)

Loyiha **to'g'ri g'oyalar ustiga qurilgan**, lekin ularning ko'pchiligi oxirigacha ulanmagan. Kod "tayyor ko'rinadi", ammo asosiy oqimlar (video generatsiya konveyeri, tenant izolatsiyasi, deploy) amalda ishlamaydi yoki xavfli.

**Kuchli tomonlar**
- Modullar grafigi toza va asiklik: `common → domain/storage/providers → pipeline/render/youtube → scheduler → api → app`; ArchUnit qoidalari bor.
- Transactional Outbox, har bir stage uchun DLX/DLQ, ShedLock (`usingDbTime()`), `@Version` barcha entity'larda, `open-in-view: false`, `ddl-auto: validate`.
- Kredit balansi: `PESSIMISTIC_WRITE` + `CHECK (balance >= 0)`; append-only ledger triggerlari; `payment_order.idempotency_key` unique.
- AES-256-GCM to'g'ri ishlatilgan (har safar yangi 12-baytli tasodifiy IV, 128-bit tag, kalit rotatsiyasi).
- YouTube kvotasi GCP-loyiha + Tinch okeani vaqti bo'yicha, pessimistic lock bilan atomik hisoblanadi.
- FFmpeg argumentlari ro'yxat sifatida uzatiladi (shell injection yo'q), temp kataloglar `finally` da tozalanadi.
- Refresh tokenlar SHA-256 hash ko'rinishida, rotatsiya zanjiri bilan; admin tokenlari faqat xotirada.
- K8s: default-deny NetworkPolicy, ExternalSecrets, non-root, `drop: ALL`, PDB.

**Zaif tomonlar (umumiy rasm)**
1. **Tenant izolatsiyasi yo'q** — har qanday foydalanuvchi boshqa tenantning job/asset/seriya/YouTube hisobini o'qiy va o'zgartira oladi.
2. **Xavfsizlik secretlari kodda hardcode** — JWT kaliti, to'lov provayderi kalitlari, seed SUPERADMIN paroli ochiq.
3. **Konveyer SCRIPT bosqichidan keyin to'xtaydi** — outbox routing xato; retry cheksiz; mock provayderlar prod'da jim fallback.
4. **Deploy yo'llarining hech biri ishlamaydi** — CI imij yig'maydi, prod deploy `echo` qiladi, k8s'da UI podlari CrashLoop.
5. **Frontend soxta muvaffaqiyat ko'rsatadi** — 2FA, job yaratish, job progressi mock ma'lumot.
6. **Testlar yolg'on ishonch beradi** — `CrossTenantSecurityTest` controllerlar umuman chaqirmaydigan metodni tekshiradi; integratsion testlar (Testcontainers) yo'q.

---

## 2. Modullar bo'yicha Tahliliy Jadval

| Modul | Stek | Asosiy vazifa | Holat | Tayyorlik |
|---|---|---|---|---|
| `common` | Java 21 | Enumlar, `ErrorCode`, `TenantContextHolder`, eventlar | Toza, kichik | 🟢 80% |
| `domain` | JPA, Flyway, PostgreSQL | 48 entity, 46 repo, migratsiyalar, billing, state machine | Repo'lar tenant-scoped emas; RLS ishlamaydi; V11 xavfli seed; triggerlar delete'ni bloklaydi | 🟠 50% |
| `storage` | AWS SDK v2, MinIO | Yuklash, presigned URL | Butun fayl heap'ga; streamlar yopilmaydi; tenant tekshiruvi `jobs/` kalitlarida ishlamaydi | 🟠 50% |
| `providers` | WebClient, Resilience4j | Gemini, Imagen, ElevenLabs, Kling | Timeout yo'q; 429 boshqaruvi yo'q; Kling 256KB limitda yiqiladi | 🟠 40% |
| `pipeline` | Spring AMQP | Script→Characters/Music→Images→Clips stage workerlari | Routing xato, retry cheksiz, idempotent emas, mock fallback, refund yo'q | 🔴 25% |
| `render` | Java + FFmpeg 6.1 | Kliplarni yig'ish, subtitr, render | Timeout ishlamaydi; uzun tranzaksiya; sahna tartibi kafolatlanmagan | 🟠 45% |
| `youtube` | Google API v3 | OAuth, vault, kvota, resumable upload | Ack yo'q, rollback dublikat video yaratadi; `invalid_grant` farqlanmaydi; tenant-scoped emas | 🟠 45% |
| `scheduler` | ShedLock | Outbox relay, publish, token health, watchdog | 1 ta scheduler thread; publish lock 50s juda qisqa | 🟠 50% |
| `api` | Spring Security, JWT | 22 controller, auth, to'lovlar, SSE | IDOR hamma joyda; JWT default kalit; staff RBAC buzuq; to'lov secretlari hardcode | 🔴 25% |
| `app` | Spring Boot 3.3.5 | Main, konfiguratsiya, logback | Default profil `local`; secret validatori noto'g'ri property'ni tekshiradi | 🟠 50% |
| `user-ui` | React 18, Vite 5 | Creator Studio | 10 joyda mock fallback; JobDetail statik; SSE/polling yo'q; refresh token localStorage'da | 🔴 30% |
| `admin-ui` | React 18, Vite 5 | Backoffice | Sessiya reload'da yo'qoladi; refresh muddatsiz | 🟠 50% |
| DevOps | Compose, k8s, Helm, GH Actions | Deploy, monitoring | Hech bir yo'l ishlamaydi; alertlar hech qayerga bormaydi | 🔴 20% |

---

## 3. Kritik Muammolar (P0 / P1)

### P0 — Zudlik bilan (prod'ga chiqishni bloklaydi)

**P0-1 ✅ [Tuzatildi — Stage 2] Butun tizim bo'ylab IDOR — tenantlararo to'liq kirish**
- `api/.../controller/JobController.java:272,309,355,373,420,452,486,628` — `videoJobRepository.findById(id)`, tenant tekshiruvi yo'q (get, approve, reject, cancel, retry, download).
- `SeriesController.java:39`, `YouTubeController.java:98,119` — `findAll()` barcha tenantlarning ma'lumotini qaytaradi.
- `AssetController.java:39,48` — istalgan asset uchun presigned URL.
- `CartoonCharacterController:45,55`, `DistributionTargetController:51,62`, `AnalyticsController:49` — xuddi shunday.
- `JobController.java:123-134` — job boshqa tenantning series/character/preset'iga havola qila oladi.
- `JobController.java:140-147` — tenant topilmasa `tenantRepository.findAll().findFirst()` ga fallback → job **tasodifiy tenantga** yoziladi.
- Domain'da Hibernate `@Filter`/`@TenantId` yo'q; RLS siyosatlari (V5) bor, lekin `app.current_tenant_id` hech qachon o'rnatilmaydi va `FORCE ROW LEVEL SECURITY` yo'q.
- **Ssenariy:** CREATOR rolidagi foydalanuvchi UUID'larni sanab, boshqa kompaniyaning videolarini yuklab oladi va job'larini bekor qiladi.

**P0-2 ✅ [Tuzatildi — Stage 1] JWT hardcode qilingan ochiq kalit bilan imzolanadi**
- `api/.../security/JwtTokenProvider.java:29`, `AuthService.java:50`, `StaffService.java:45` — `${kidstoon.jwt.secret:KidsToonStudioSuperSecretKey...}`.
- YAML va `StartupSecretsValidator` esa **boshqa** property'ni (`kidstoon.security.jwt-secret`) o'rnatadi/tekshiradi → validator o'tadi, imzo esa default kalit bilan.
- **Ssenariy:** repo'ni ko'rgan har kim `{"isStaff":true,"staffRole":"SUPERADMIN"}` tokenini soxtalashtiradi.
- Shuningdek: `jwt-access-expiration-minutes: 15` ishlatilmaydi, amalda `validity-hours` (1 soat).

**P0-3 ✅ [Tuzatildi — Stage 1] Ochiq parolli, MFA'siz SUPERADMIN seed qilingan**
- `domain/.../db/migration/V11__seed_default_staff_user.sql:27-56` — `staff@` va `admin@kidstoon.uz`, parol izohda ochiq yozilgan, `mfa_secret = NULL`.
- `StaffService.java:79` — `mfaSecret == null` bo'lsa TOTP o'tkazib yuboriladi.

**P0-4 ✅ [Tuzatildi — Stage 1 secretlar ✅ / Stage 3 callback yo'llari ✅] To'lov callbacklari soxtalashtiriladi**
- `api/.../payment/config/PaymentProperties.java:19,27,33` — `payme_test_secret_key`, `click_test_secret_key`, `whsec_mock` default qiymatlari; validator tekshirmaydi.
- **Ssenariy:** `Authorization: Basic Paycom:payme_test_secret_key` bilan `PerformTransaction` → bepul kreditlar.
- Qo'shimcha: `SecurityConfig.java:73` — `/api/v1/payments/**` to'liq `permitAll` (faqat webhook yo'llari bo'lishi kerak).

**P0-5 ✅ [Tuzatildi — Stage 1] Har qanday staff o'zini SUPERADMIN qila oladi**
- `StaffAuthController.java:68,75,82,92` — `hasRole('STAFF_SUPERADMIN') or hasRole('STAFF')` → har bir staff mos keladi. SUPPORT staff yarata va rollarni o'zgartira oladi.
- `StaffBillingController` — SUPPORT kreditlarni o'zgartira va refund qila oladi.

**P0-6 ✅ [Tuzatildi — Stage 1] Profil o'rnatilmasa prod dev secretlar bilan ishlaydi**
- `app/src/main/resources/application.yml:5` — `active: ${SPRING_PROFILES_ACTIVE:local}` → dev JWT/AES kalitlari + validator yumshoq rejimda.

**P0-7 ✅ [Tuzatildi — Stage 4] Video konveyeri SCRIPT bosqichidan keyin to'xtaydi**
- Barcha workerlar `StageExecutionEvent` bilan yozishga o'tkazildi (`Script/Character/Music/Image/ClipStageWorker`); `RenderStageWorker` esa har bir target uchun `DistributionTriggerEvent` chiqaradi.
- `OutboxRelayJob` endi xom UTF-8 JSON baytlar va `__TypeId__` header yuboradi, noma'lum stage/eventType uchun `IllegalStateException` tashlaydi va `SENT` dan oldin RabbitMQ publisher confirm (`CorrelationData` + `mandatory=true`) kutadi.
- `PipelineQueues.QUEUE_JOB_STATUS` + `JobStatusEventListener` orqali SSE status eventlari ham uzilishsiz marshrutlanadi; `RabbitMqPipelineReliabilityIT` real RabbitMQ + PostgreSQL bilan tasdiqlandi.

**P0-8 ✅ [Tuzatildi — Stage 4] DistributionWorker ack qilmaydi; xato holatlari rollback bo'ladi → dublikat YouTube videolar**
- `DistributionWorker` endi `Channel` + `@Header(AmqpHeaders.DELIVERY_TAG)` qabul qiladi va `heavyStageRabbitListenerContainerFactory` (`ackMode = MANUAL`, `prefetch = 1`) da ishlaydi.
- `resumableUploader.uploadVideo` va `postUploadProcessor.processPostUpload` DB tranzaksiyasidan tashqarida bajariladi; `youtubeVideoId` post-uploaddan oldin alohida tranzaksiyada saqlanadi; xatolikda retry yoki `basicReject` ishlaydi.

**P0-9 ✅ [Tuzatildi — Stage 4] Retry cheksiz — attempt hisoblagichi o'smaydi**
- `basicNack(tag, false, true)` barcha 6 ta stage workerda olib tashlandi; `RabbitStageRetryDispatcher` va `pipeline.<stage>.retry` TTL navbatlari (`30s · 2^(attempt-1)` + `attempt + 1`) bilan almashtirildi.
- Retryable bo'lmagan xatolar yoki `attempt >= maxAttempts` (3) bo'lsa `StageExecutionCoordinator` + `JobFailureService.failAndRefund` kreditlarni qaytarib DLQ ga (`basicReject`) yuboradi.

**P0-10 ✅ [Tuzatildi — Stage 5] Prod'da jim Mock fallback — bolalar xavfsizligi QC chetlab o'tiladi**
- Barcha `Mock*Provider` klasslariga `@Profile({"local", "test"})` qo'yildi; bazaviy [application.yml](file:///d:/My-project/kidstoon-studio/app/src/main/resources/application.yml) dagi `MOCK` defaultlari olib tashlandi.
- `ResilientLlm/Image/Music/VideoProvider` + `ResilientProviderSupport` endi xatoda jim mock fallback qilmaydi (`FAILED` loglanadi va exception tashlanadi).
- `GeminiLlmProvider.evaluateImageQuality` & `generateScript`, `KlingVideoProvider` va `ImageStageWorker` (3 urinishdan keyin QC rad qilsa ham `bestResult` ni qabul qilish o'rniga xato berish) to'liq fail-closed holatga keltirildi; Google API kalitlari query paramdan `x-goog-api-key` headerga o'tkazildi.

**P0-11 ✅ [Tuzatildi — Stage 7] Frontend soxta 2FA, soxta job holati va barcha mock fallbacklar olib tashlandi**
- Barcha `.catch(() => ...)` mock fallbacklar (`CreateWizardPage`, `JobDetailPage`, `TeamPage`, `ForgotPasswordPage`) va qattiq kodlangan soxta ro'yxatlar (`DashboardPage`, `VideosPage`, `ChannelsPage`, `CharactersPage`, `BillingPage`, `CalendarPage`, `AnalyticsPage`, `SettingsPage`) haqiqiy backend API chaqiruvlariga almashtirildi (`types/api.ts` tiplari bilan).
- `JobDetailPage` haqiqiy `GET /jobs/{id}` + `useJobProgressEvents` hooki (`POST /jobs/{id}/events/ticket` -> `EventSource('/api/v1/jobs/{id}/events?ticket=...')`, eksponensial reconnect, unmount `close()`, SSE uzilganda 5s polling fallback) va `<video>` preview/download/retry/cancel ga ulandi.
- `CreateWizardPage` enum xaritasi (`LANDSCAPE_16_9`, `SHORTS_9_16`, `REQUIRE_APPROVAL`, `AUTO_PUBLISH`, `SCHEDULE`) va `POST /billing/quote` narx hisoblashiga o'tkazildi.
- `user-ui` va `admin-ui` ga global `ErrorBoundary`, Vitest + React Testing Library testlari (`npm test`) va `admin-ui/vite.config.ts` `3001` port qo'shildi.

**P0-12 ⏳ [Stage 9 — manifest, Dockerfile, Nginx va CI/CD tuzatildi; jonli klaster/registry deploy tashqi muhitda tekshiriladi]**
- `.github/workflows/deploy-production.yml` va `deploy-staging.yml` haqiqiy Maven + Vite build, `docker/build-push-action@v5` (barcha 4 ta imij), `azure/k8s-set-context@v4`, `helm upgrade --install --atomic`, `curl -fsS` smoke tekshiruv va rollback bilan yangilandi (`|| echo` olib tashlandi).
- `deploy/helm/kidstoon-studio/values.yaml` va `templates/secret.yaml` dan `CHANGE_ME_...` standart secretlar olib tashlanib, `required` va `externalSecretName` qo'llandi; [16-ui-deployments.yaml](file:///d:/My-project/kidstoon-studio/deploy/k8s/16-ui-deployments.yaml), `service-ui.yaml`, `networkpolicy.yaml` (`53` DNS + `8080` core-api egress) va `BACKEND_UPSTREAM`/`NGINX_RESOLVER` qo'shildi.
- `ci.yml` Maven (`./mvnw -B verify`), UI (`npm ci`, `lint`, `test`, `build`) artifactlarini yaratib, Docker imijlarini yig'ishga uzatadi. (Jonli cloud Kubernetes/container registry deploy ushbu lokal muhitda ishga tushirilmagan.)

### P1 — Yuqori

| # | Muammo | Joy |
|---|---|---|
| P1-1 ✅ | [Tuzatildi — Stage 2 SSE auth ✅ / Stage 8 Actuator & Swagger ✅] DB bir martalik `sse_ticket` joriy qilindi; faqat `/actuator/health`, `liveness`, `readiness` ochiq qoldirildi (`show-details: when-authorized`), `/actuator/**` va `/v3/api-docs/**` / `/swagger-ui/**` `STAFF` roliga yopildi; [application-prod.yml](file:///d:/My-project/kidstoon-studio/app/src/main/resources/application-prod.yml) da `management.server.port=8081` va Swagger o'chirildi | `SecurityConfig.java`, `application.yml`, `application-prod.yml` |
| P1-2 ✅ | Account lockout va refresh-reuse detection ishlamaydi — `RuntimeException` throw qilinganda saqlangan hisoblagich rollback bo'ladi | `AuthService.java:127-136`, `RefreshTokenService.java:73-78` |
| P1-3 ✅ | MFA tiketi access token sifatida qabul qilinadi (bir xil kalit, `typ` claim yo'q) — faqat parol bilan kirish | `AuthService.java:316`, `JwtAuthFilter` |
| P1-4 ✅ | MFA: secret va recovery kodlarni klient tanlaydi; ochiq matnda saqlanadi; TOTP replay; urinishlar limiti yo'q | `AuthService.java:256-267`, `UserAccount.java:66-72` |
| P1-5 ✅ | Staff impersonation: istalgan staff JWT + `X-Tenant-Id` header → tenant almashadi, audit yo'q, VIEWER cheklovi o'qilmaydi | `JwtAuthFilter.java:58-70` |
| P1-6 ✅ | Staff audit log noto'g'ri odamga yoziladi — principal null, "jadvaldagi birinchi staff"ga fallback | `StaffBillingController.java:225-233` |
| P1-7 ✅ | Refresh suspended/o'chirilgan/tenantdan chiqarilgan foydalanuvchiga 30 kungacha VIEWER kirish beradi | `AuthService.java:116,208-209` |
| P1-8 ✅ | [Tuzatildi — Stage 3] Payme cancel kreditlarni qaytaradi (`CreditService.revokeCredits`), `GetStatement` range queryga o'tdi; Click/Stripe `CANCELLED` buyurtmani tiriltirmaydi va summani tekshiradi; Stripe 300s timestamp tolerance | `PaymeMerchantService.java`, `ClickShopService.java`, `StripePaymentService.java` |
| P1-9 ✅ | [Tuzatildi — Stage 5] `ResilientProviderSupport` + `ProviderCostTracker` har bir provayder chaqiruvida `TenantContextHolder` va `MDC.jobId` orqali `tenantId`/`jobId` ni bog'laydi; `validateBudget(null)` fail-closed (`ACCESS_DENIED`) | `ResilientProviderSupport.java`, `ProviderCostTracker.java` |
| P1-10 ✅ | Controllerlar JPA entity qaytaradi (`TenantController`, `StaffAdminController` DTO'ga o'tkazildi, secretlarga `@JsonIgnore` qo'yildi) | `TenantController.java`, `StaffAdminController.java` |
| P1-11 ✅ | [Tuzatildi — Stage 4] Parallel `CHARACTERS`/`MUSIC` join (`V14` `characters_completed`, `music_completed` + `findByIdWithLock` + `completeParallelBranch`) har ikki tugash tartibida xatosiz ishlaydi | `JobStateMachine.java`, `CharacterStageWorker.java`, `MusicStageWorker.java`, `V14` |
| P1-12 ✅ | [Tuzatildi — Stage 6] `ProcessExecutor` chiqishni temp log faylga yo'naltiradi va timeoutda `descendants().destroyForcibly()` bajaradi; `FFprobeVerifier` >= 95% davomiylikni tekshiradi (`RenderStageWorker` to'liq `durationSec` uzatadi); sahna tartibi + yetishmayotgan klipda fail-closed, `-nostats -loglevel error`, temp katalog tozalash va graceful shutdown qo'shildi | `ProcessExecutor.java`, `FFprobeVerifier.java`, `RenderStageWorker.java` |
| P1-13 ✅ | [Tuzatildi — Stage 4] Barcha workerlarda `JobStageRun` idempotency (`findFirstByJobIdAndStageAndInputHashAndStatus`), `V14` `uk_asset_active_slot` unikal indeksi va DB commit → `basicAck` tartibi joriy qilindi | `Character/Music/Image/Clip/RenderStageWorker`, `V14` |
| P1-14 ✅ | [Tuzatildi — Stage 4] Yagona `JobFailureService.failAndRefund` barcha stage workerlar, `StuckJobWatchdog` va `DistributionWorker` da kreditlarni idempotent qaytaradi va xabarnoma yozadi | `JobFailureService.java`, `StageExecutionCoordinator.java`, `StuckJobWatchdog.java` |
| P1-15 ✅ | [Tuzatildi — Stage 6] `GoogleOAuthService` faqat HTTP 400 `invalid_grant`/`invalid_client` da `NEEDS_RECONNECT` belgilaydi (5xx/tarmoq xatosida saqlanmaydi); access token xotirada keshlanadi (`60s` zaxira bilan); `ResumableUploader` chunklarni fayldan stream qiladi, 308 body'ni chiqarib yuboradi, xatoda kvotani qaytaradi (`QuotaManager` `ON CONFLICT DO NOTHING` bilan), `ScheduledPublishJob` `PT10M` lock va atomik claim ishlatadi | `GoogleOAuthService.java`, `ResumableUploader.java`, `QuotaManager.java`, `ScheduledPublishJob.java` |
| P1-16 ✅ | YouTube hisobi upsert `(tenant_id, google_subject)` bo'yicha tenantga bog'landi (`V13`, `GoogleOAuthService`) | `GoogleOAuthService.java`, `V13` |
| P1-17 ✅ | Presigned URL va S3 kalit tekshiruvi barcha obyektlarda `tenants/{tenantId}/...` prefiksini majburiy qildi (15m TTL) | `TenantStorageKeyResolver.java` |
| P1-18 ✅ | [Tuzatildi — Stage 5] `WebClientConfig` connect (5s), response/read/write (60s) timeout va 16 MB codec limiti bilan sozlandi; barcha `.block(Duration)` cheklangan va `ProviderHttpSupport` 429 (`Retry-After`) + 5xx retry qo'llaydi | `WebClientConfig.java`, `ProviderHttpSupport.java` |
| P1-19 ✅ | [Tuzatildi — Stage 5] `KlingVideoProvider` `WebClient.create()` o'rniga injeksiya qilingan builder + `DataBufferUtils` stream-to-file va konfiguratsiya qilinadigan polling ishlatadi; xatolarda jimgina Ken Burns ga tushmaydi | `KlingVideoProvider.java`, `ProviderHttpSupport.java` |
| P1-20 ✅ | [Tuzatildi — Stage 4] `RabbitMqTopologyConfig` `SimpleRabbitListenerContainerFactoryConfigurer` orqali `yml` sozlamalarini qo'llaydi; og'ir navbatlar (`clips`, `render`, `distribution`) uchun `heavyStageRabbitListenerContainerFactory` (`prefetch=1`) yaratildi | `RabbitMqTopologyConfig.java` |
| P1-21 ✅ | [Tuzatildi — Stage 9] KEDA `queueName: "pipeline.render"` ga o'tkazildi ([13-keda-scaledobject.yaml](file:///d:/My-project/kidstoon-studio/deploy/k8s/13-keda-scaledobject.yaml), Helm `scaledobject.yaml`); [12-hpa.yaml](file:///d:/My-project/kidstoon-studio/deploy/k8s/12-hpa.yaml) dan render-worker HPA olib tashlandi va `values.yaml` da `renderWorker.autoscaling.enabled: false` qilindi | `13-keda-scaledobject.yaml`, `12-hpa.yaml`, `helm` |
| P1-22 ✅ | [Tuzatildi — Stage 9] [Dockerfile.render-worker](file:///d:/My-project/kidstoon-studio/deploy/Dockerfile.render-worker) JRE 21 + `exec java` + `pgrep` healthcheck ga o'tkazildi; [11-render-worker-deployment.yaml](file:///d:/My-project/kidstoon-studio/deploy/k8s/11-render-worker-deployment.yaml) va Helm `deployment-render.yaml` ga `livenessProbe`/`readinessProbe`, `terminationGracePeriodSeconds: 900`, `emptyDir` scratch (`sizeLimit: 20Gi`) va `seccompProfile: RuntimeDefault` qo'shildi; `03-pvc.yaml` olib tashlandi (Helm `pvc.yaml` standart o'chirildi) | `Dockerfile.render-worker`, `k8s/11`, `deployment-render.yaml`, `pvc.yaml` |
| P1-23 ✅ | [Tuzatildi — Stage 8] `security-headers.conf` alohida ajratilib `server`, `/assets/` va `/index.html` bloklarida `include` qilindi; CSP (`frame-ancestors 'none'; object-src 'none'`), HSTS, `Permissions-Policy`, admin uchun `X-Frame-Options: DENY`, eskirgan `X-XSS-Protection` olib tashlandi; `client_max_body_size 500m`/`50m`, auth `limit_req_zone` va `8080` non-root port o'rnatildi | `user-ui/nginx.conf`, `admin-ui/nginx.conf`, `security-headers.conf` |
| P1-24 ✅ | [Tuzatildi — Stage 8] `resolver ${NGINX_RESOLVER} valid=30s` va `set $backend_upstream "http://${BACKEND_UPSTREAM}"` (`/etc/nginx/templates/default.conf.template` orqali `envsubst`) joriy qilinib Docker/K8s DNS kesh muammosi hal qilindi | `user-ui/nginx.conf`, `admin-ui/nginx.conf`, `Dockerfile` |
| P1-25 ✅ | Creator UI refresh tokeni localStorage'da; parallel 401'larda single-flight yo'q | `user-ui/src/api/client.ts:27-44,84-118` |
| P1-26 ✅ | [Tuzatildi — Stage 1 ✅ / Stage 9 ✅] Admin refresh `HttpOnly` cookie + 8h mutlaq limit bilan cheklandi; Helm [ingress.yaml](file:///d:/My-project/kidstoon-studio/deploy/helm/kidstoon-studio/templates/ingress.yaml) da `admin.kidstoon.uz` uchun `adminWhitelistSourceRange` majburiy qo'llandi | `admin-ui/src/api/client.ts`, `StaffAuthController.java`, `helm/ingress.yaml` |
| P1-27 ✅ | [Tuzatildi — Stage 9] [docker-compose.yml](file:///d:/My-project/kidstoon-studio/deploy/docker-compose.yml) barcha portlarni `127.0.0.1` ga bog'ladi, `--web.enable-lifecycle` olib tashlandi, `GRAFANA_ADMIN_USER`/`GRAFANA_ADMIN_PASSWORD` `admin/admin` o'rniga qo'yildi, `app` va `render-worker` ga CPU/RAM limitlari berildi | `deploy/docker-compose.yml` |
| P1-28 ✅ | [Tuzatildi — Stage 9] [security-scan.yml](file:///d:/My-project/kidstoon-studio/.github/workflows/security-scan.yml) da `|| true` olib tashlandi, Semgrep `1.95.0` (`--error`) va Trivy `0.28.0` (`exit-code: '1'`, `@master` emas) pin qilindi, `npm audit --audit-level=high` qo'shildi | `.github/workflows/security-scan.yml` |
| P1-29 ✅ | [Tuzatildi — Stage 9] [alertmanager.yml](file:///d:/My-project/kidstoon-studio/deploy/monitoring/alertmanager/alertmanager.yml) va `alertmanager:9093` Compose/Prometheus integratsiyasi qo'shildi; [alert_rules.yml](file:///d:/My-project/kidstoon-studio/deploy/monitoring/prometheus/alert_rules.yml) haqiqiy `kidstoon_provider_errors_total`, `kidstoon_jobs_by_status`, `kidstoon_stage_duration_seconds_count` va `pipeline\..*` navbat nomlariga moslandi | `deploy/monitoring/*` |

---

## 4. O'rta va Kichik Muammolar (P2 / P3)

### P2
- **Uzun DB tranzaksiyalari:** ⏳ (`DistributionWorker` va `RenderStageWorker` da tashqi IO/FFmpeg `TransactionTemplate` tashqarisiga chiqarilgan — Stage 4/6; qolgan AI workerlar bilan mutanosib).
- **Xotira:** ✅ [Tuzatildi — Stage 6] `S3StorageServiceImpl.uploadFile` stream SHA-256 + `RequestBody.fromFile` ishlatadi; `ResumableUploader` videoni temp faylga tushirib `FileChannel` orqali 8MB chunklarda yuboradi.
- **Resurs sizishi:** ✅ [Tuzatildi — Stage 6] `S3StorageServiceImpl.download`/`downloadBytes` `ResponseInputStream` ni `try-with-resources` da yopadi; `ResumableUploader` injeksiya qilingan `WebClient` va `exchangeToMono`/`releaseBody` + `.block(Duration)` ishlatadi.
- **Kvota:** ✅ [Tuzatildi — Stage 6] `ResumableUploader` upload yakunlanmasidan xato yuz bersa `quotaManager.releaseQuota` orqali 1600 birlikni qaytaradi.
- **Render:** ✅ [Tuzatildi — Stage 6] `RenderStageWorker` sahnalarni `sceneIndex` bo'yicha tartiblaydi, klip/rasm yetishmasa fail-closed to'xtaydi va startda eski `kidstoon_render_*` kataloglarni tozalaydi.
- **Scheduler:** ✅ [Tuzatildi — Stage 6] `ScheduledPublishJob` `lockAtMostFor=PT10M` va atomik `claimTargetStatus` bilan himoyalandi (`Scheduler` pool sozlamasi avvalroq qo'shilgan).
- **Token vault:** `TokenVaultService.java:47` hardcode default kalit; bo'sh kalit → har bootda tasodifiy kalit; noma'lum `keyId` primary'ga jimgina fallback; AAD yo'q.
- **Rate limiting:** ⏳ [Stage 8] `RateLimitingFilter` `JwtAuthFilter` dan keyin ishlaydi (`TenantContextHolder` userId/tenantId kaliti bilan); raw `X-Forwarded-For` faqat ishonchli ichki proxylardan qabul qilinadi (`server.forward-headers-strategy: native`); bucket maplari LRU `20_000` ga cheklangan (`WebhookService` SSRF `SsrfValidator` bilan yopildi ✅); Redis distributed bucket ixtiyoriy keyingi bosqichda.
- **Migratsiyalar:** immutability triggerlari tenant/job o'chirishni bloklaydi (`ON DELETE SET NULL` = UPDATE → trigger raise; V5:131, V9:31) → GDPR purge yiqiladi. Audit hash zanjiri saqlanmaydigan `Instant.now()` ni o'z ichiga oladi → tekshirib bo'lmaydi.
- **GlobalExceptionHandler:** `HttpMessageNotReadable`, `MethodArgumentTypeMismatch`, `ObjectOptimisticLockingFailure`, `DataIntegrityViolation`, `NoResourceFound` → 500; `AuthenticationEntryPoint` yo'q (401 o'rniga 403); signup email enumeration.
- **API key scope'lari** hech qayerda tekshirilmaydi; Telegram webhook `X-Telegram-Bot-Api-Secret-Token`siz.
- **SSE tiketlari** xotirada → bir nechta instansiyada ishlamaydi. `ROLE_ADMIN` hech qachon berilmaydi → Admin controllerlariga yetib bo'lmaydi.
- **Bitta a'zoning erasure so'rovi butun tenantni suspend qiladi** (`ComplianceController.java:209-230`).
- **DevOps:** ✅ [Tuzatildi — Stage 9] [logback-spring.xml](file:///d:/My-project/kidstoon-studio/app/src/main/resources/logback-spring.xml) profillari o'zaro istisno qilindi (`!docker & !prod & !kubernetes`), `scan="false"` o'rnatildi va `actorEmail` PII o'rniga `requestId`/`tenantId` qoldirildi; Compose resource limitlari, app `startupProbe`, `readOnlyRootFilesystem`, K8s/Helm `8081` management portlari, `05-migration-job.yaml` va `ingress-nginx` (snipetsiz) tuzatildi.
- **Frontend:** ⏳ [Stage 7/9] Global `ErrorBoundary`, Vitest + Testing Library unit testlari (`user-ui` 6, `admin-ui` 2) qo'shildi, mock fallbacklar tozalandi; `ci.yml` da `npm ci` + `lint` + `test` + `build` ulandi.
- **MinIO healthcheck:** ✅ [Tuzatildi — Stage 9] `curl` yoki `mc ready local` fallback qo'shildi (`deploy/docker-compose.yml`).

### P3
- Argon2 `defaultsForSpringSecurity_v5_8` (m=16MiB) — OWASP bo'yicha m≥19MiB tavsiya.
- Gemini API kaliti header'ga (`x-goog-api-key`) o'tkazildi ✅ [Stage 5]; refresh token revoke endi `?token=` emas, POST `application/x-www-form-urlencoded` body'da yuboriladi ✅ [Stage 6].
- ✅ [Stage 6] ASS subtitrlarda `\`, `{`, `}` va qator uzilishlari `SubtitleGenerator.escapeAssText` orqali escape qilindi.
- ⏳ `QuotaManager` birinchi-insert poygasi `ON CONFLICT DO NOTHING` bilan tuzatildi ✅ [Stage 6]; `QuotaResetJob` `10_000` ni hardcode qiladi ❌.
- ✅ [Stage 6] `S3StorageServiceImpl` presigned URL keshi LRU `1000` yozuv bilan cheklandi; `deletePrefix` va `cleanupIntermediates` `continuationToken` orqali paginatsiya qiladi va 1000 tadan paketlab o'chiradi.
- ✅ [Stage 9] [Dockerfile.mc](file:///d:/My-project/kidstoon-studio/deploy/Dockerfile.mc) pin qilingan `minio/mc:RELEASE.2024-05-09T17-04-24Z` dan multi-stage nusxa oladi; [Dockerfile.render-worker](file:///d:/My-project/kidstoon-studio/deploy/Dockerfile.render-worker) JRE 21 ga o'tdi; CI actionlar versiyaga pin qilindi.
- `.env.example` prod'ga ko'chirib qo'yish mumkin bo'lgan qiymatlar bilan; `listen [::]:80` IPv6 o'chirilgan hostlarda yiqiladi.

---

## 5. Amaliy Kod Yechimlari

### 5.1 Tenant-scoped repository + ArchUnit qoidasi (P0-1)

```java
// domain/.../repository/VideoJobRepository.java
Optional<VideoJob> findByIdAndTenantId(UUID id, UUID tenantId);

// common/.../tenant/TenantContextHolder.java
public static UUID requireTenantId() {
    UUID id = getTenantId();
    if (id == null) throw new KidsToonException(ErrorCode.ACCESS_DENIED, "No tenant context");
    return id;
}

// api/.../controller/JobController.java
- VideoJob job = videoJobRepository.findById(id)
+ VideoJob job = videoJobRepository.findByIdAndTenantId(id, TenantContextHolder.requireTenantId())
          .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found"));
```

Va regressiyaga qarshi ArchUnit qoidasi:
```java
@ArchTest
static final ArchRule no_unscoped_lookups_in_controllers =
    noClasses().that().resideInAPackage("..api.controller..")
        .should().callMethodWhere(target(name("findById").or(name("findAll")))
            .and(target(owner(assignableTo(JpaRepository.class)))))
        .because("tenant-scoped lookups are mandatory (IDOR)");
```
Uzoq muddatda: Hibernate 6 `@TenantId` yoki har so'rovda yoqiladigan `@Filter` + `SET LOCAL app.current_tenant_id` va `FORCE ROW LEVEL SECURITY` (defense-in-depth).

### 5.2 Yagona JWT secret, defaultsiz (P0-2, P0-6)

```java
// api/.../security/JwtProperties.java
@Validated
@ConfigurationProperties("kidstoon.security")
public record JwtProperties(
    @NotBlank @Size(min = 32) String jwtSecret,
    @NotNull Duration jwtAccessTtl,      // 15m
    @NotNull Duration jwtRefreshTtl) {}

// JwtTokenProvider / AuthService / StaffService — @Value o'rniga JwtProperties inject qilinadi
```
```yaml
# application.yml
spring:
  profiles:
-   active: ${SPRING_PROFILES_ACTIVE:local}
+   active: ${SPRING_PROFILES_ACTIVE}     # o'rnatilmasa — start yiqiladi
```
Access/MFA tokenlarini ajratish: `claim("typ","access")` va `JwtAuthFilter` da `!"access".equals(typ)` → reject.

### 5.3 Staff RBAC (P0-5)

```java
- @PreAuthorize("hasRole('STAFF_SUPERADMIN') or hasRole('STAFF')")
+ @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
```
`StaffBillingController` kredit/refund metodlariga ham xuddi shunday. V11 seed'ni o'chirish o'rniga yangi `V12__disable_seed_staff.sql` (migratsiyani tahrirlash checksum'ni buzadi):
```sql
UPDATE staff_user SET status = 'DISABLED'
 WHERE email IN ('staff@kidstoon.uz','admin@kidstoon.uz');
```
`StaffService.java:79`: `mfaSecret == null` → "MFA ro'yxatdan o'tish majburiy" holati, o'tkazib yuborish emas.

### 5.4 To'lov secretlari (P0-4)

```java
// PaymentProperties.java — barcha default qiymatlarni olib tashlash
- private String secretKey = "payme_test_secret_key";
+ @NotBlank private String secretKey;
```
`SecurityConfig`: `/api/v1/payments/**` o'rniga faqat aniq webhook yo'llari (`/api/v1/payments/payme/callback`, `/click/*`, `/stripe/webhook`). Payme Basic auth: `MessageDigest.isEqual` va login (`Paycom`) tekshiruvi.

### 5.5 Outbox relay — to'g'ri routing va xom bayt (P0-7)

```java
// workerlar: eventType'ni aniq yozish
- outboxService.enqueue("VideoJob", job.getId().toString(), "STAGE_READY", payload);
+ outboxService.enqueue("VideoJob", job.getId().toString(), "StageExecutionEvent", payload);

// OutboxRelayJob — String'ni qayta JSON-kodlamaslik
MessageProperties props = new MessageProperties();
props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
props.setHeader("__TypeId__", typeIdFor(message.getEventType()));
if (priority > 0) props.setPriority(priority);
RabbitMQTraceContextAccessor.injectTraceContext(props.getHeaders(), message.getAggregateId());
rabbitTemplate.send(PIPELINE_EXCHANGE, routingKey,
        new Message(message.getPayload().getBytes(StandardCharsets.UTF_8), props));

// determineRoutingKey: noma'lum stage → exception (jim "stage.x" emas)
default -> throw new IllegalStateException("Unknown stage: " + stage);
```
```yaml
spring.rabbitmq:
  publisher-confirm-type: correlated
  publisher-returns: true
  template.mandatory: true
```

### 5.6 Haqiqiy retry/backoff (P0-9)

```java
// nack(requeue=true) o'rniga: ack + attempt+1 bilan kechiktirilgan qayta nashr
} catch (Exception e) {
    if (event.getAttempt() >= MAX_ATTEMPTS || isNonRetryable(e)) {
        jobFailureService.failAndRefund(job.getId(), e);   // P1-14: yagona yo'l
        channel.basicReject(tag, false);                    // → DLQ
    } else {
        outboxService.enqueue("VideoJob", jobId, "StageRetryEvent",
            event.withAttempt(event.getAttempt() + 1));     // TTL retry queue → dead-letter qaytadi
        channel.basicAck(tag, false);
    }
}
```
Topologiya: `pipeline.<stage>.retry` navbati, `x-message-ttl` = 30s·2^attempt (yoki per-message expiration), `x-dead-letter-exchange` = asosiy exchange.

### 5.7 DistributionWorker — ack va dublikatga qarshi (P0-8)

```java
@RabbitListener(queues = "pipeline.distribution")
public void handle(DistributionTriggerEvent event, Channel ch,
                   @Header(AmqpHeaders.DELIVERY_TAG) long tag) throws IOException {
    try {
        DistributionTarget t = tx.execute(s -> loadAndMarkUploading(event)); // qisqa tx
        if (t.getYoutubeVideoId() == null) {
            String videoId = uploader.upload(t);                   // tx tashqarisida
            tx.executeWithoutResult(s -> saveVideoId(t.getId(), videoId)); // darhol, REQUIRES_NEW
        }
        postUploadProcessor.process(t.getId());  // xatosi videoId'ni rollback qilmaydi
        ch.basicAck(tag, false);
    } catch (Exception e) {
        tx.executeWithoutResult(s -> markFailed(event.getTargetId(), e)); // o'z tranzaksiyasida
        ch.basicReject(tag, false);
    }
}
```

### 5.8 Mock provayderlarni profilga bog'lash; QC'da fallback yo'q (P0-10)

```java
@Service("mockLlmProvider")
+ @Profile({"local", "test"})
public class MockLlmProvider implements LlmProvider { ... }

// ResilientLlmProvider.evaluateImageQuality
} catch (Exception e) {
-   return fallback.evaluateImageQuality(request);
+   throw new ProviderException("Image QC unavailable — failing closed", e); // xavfsizlik tekshiruvi yopiq holatda yiqiladi
}
```

### 5.9 FFmpeg timeout (P1-12)

```java
Path log = Files.createTempFile(workDir, "ffmpeg", ".log");
ProcessBuilder pb = new ProcessBuilder(cmd)
        .redirectErrorStream(true)
        .redirectOutput(log.toFile());          // pipe deadlock yo'q
Process p = pb.start();
if (!p.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
    p.descendants().forEach(ProcessHandle::destroyForcibly);
    p.destroyForcibly();
    throw new RenderTimeoutException(tail(log, 50));
}
// cmd'ga: "-nostats", "-loglevel", "error"
```

### 5.10 Provayder HTTP timeoutlari (P1-18, P1-19)

```java
@Bean
WebClient.Builder providerWebClientBuilder() {
    HttpClient http = HttpClient.create()
        .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5_000)
        .responseTimeout(Duration.ofSeconds(60));
    return WebClient.builder()
        .clientConnector(new ReactorClientHttpConnector(http))
        .codecs(c -> c.defaultCodecs().maxInMemorySize(16 * 1024 * 1024));
}
// KlingVideoProvider: WebClient.create() o'rniga shu builder; katta MP4 uchun DataBufferUtils.write(..., file)
```

### 5.11 RabbitMQ listener factory (P1-20)

```java
@Bean
SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
        SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory cf) {
    var f = new SimpleRabbitListenerContainerFactory();
    configurer.configure(f, cf);               // yml'dagi prefetch/concurrency qo'llanadi
    f.setAcknowledgeMode(AcknowledgeMode.MANUAL);
    return f;
}
// og'ir stage'lar uchun alohida factory: prefetch=1
```

### 5.12 Frontend — soxta muvaffaqiyatni olib tashlash (P0-11)

```tsx
// user-ui/src/pages/creator/SettingsPage.tsx
const handleStartMfaSetup = async () => {
  setMfaError(null);
  try {
    const res = await apiClient<MfaSetupResponse>('/auth/mfa/setup', { method: 'POST' });
    setMfaSecret(res.secret); setMfaQrUri(res.qrCodeUri);
  } catch (e) {
    setMfaError(t('settings.mfa.setupFailed'));
  }
};

const handleEnableMfa = async (e: React.FormEvent) => {
  e.preventDefault();
  try {
    await apiClient('/auth/mfa/enable', {
      method: 'POST',
      body: JSON.stringify({ code: mfaVerifyCode }), // secret server tomonda saqlanadi (P1-4)
    });
    setMfaEnabledSuccess(true);
  } catch {
    setMfaError(t('settings.mfa.invalidCode'));   // muvaffaqiyat FAQAT 2xx'da
  }
};
```

### 5.13 Nginx — dinamik DNS, headerlar, SSE (P0-12, P1-23, P1-24)

```nginx
# security-headers.conf (har bir location'da include qilinadi)
add_header X-Frame-Options "DENY" always;
add_header X-Content-Type-Options "nosniff" always;
add_header Referrer-Policy "strict-origin-when-cross-origin" always;
add_header Strict-Transport-Security "max-age=31536000; includeSubDomains" always;
add_header Content-Security-Policy "default-src 'self'; img-src 'self' data: https:; media-src 'self' https:; connect-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'self'" always;

# default.conf.template  (envsubst: API_UPSTREAM, DNS_RESOLVER)
resolver ${DNS_RESOLVER} valid=10s ipv6=off;    # Docker: 127.0.0.11, k8s: kube-dns IP
client_max_body_size 512m;

server {
  listen 8080;                                   # non-root uchun
  location /api/v1/jobs/ {
    set $api http://${API_UPSTREAM};
    proxy_pass $api;
    proxy_http_version 1.1;
    proxy_set_header Connection "";
    proxy_buffering off;                         # SSE
    proxy_read_timeout 1h;
  }
  location /api/ {
    set $api http://${API_UPSTREAM};
    proxy_pass $api;
    proxy_http_version 1.1;
    proxy_set_header Connection "";              # upstream keepalive saqlanadi
    proxy_read_timeout 60s;
  }
  location / {
    include /etc/nginx/security-headers.conf;
    try_files $uri /index.html;
  }
}
```

### 5.14 Actuator va secretlar (P1-1)

```yaml
management:
  server.port: 8081                    # ingress'ga chiqarilmaydi
  endpoint.health.show-details: when-authorized
  endpoints.web.exposure.include: health,prometheus
```
`SecurityConfig`: `/actuator/**` → faqat `/actuator/health/liveness`, `/actuator/health/readiness`. `/api/v1/jobs/*/progress|events` → `permitAll` olib tashlanadi, SSE tiket (bir martalik, tenant-tekshirilgan) talab qilinadi.

---

## 6. Keyingi Qadamlar Rejasi (Roadmap) — Prod'dan oldin majburiy 5 ta vazifa

| # | Vazifa | Yopadi | Tugash mezoni |
|---|---|---|---|
| **1** | **Secretlar va autentifikatsiyani mustahkamlash** — yagona `JwtProperties` (defaultsiz), default profilni olib tashlash, to'lov secretlari defaultsiz, V11 seed'ni o'chirish (V12), staff RBAC'ni `STAFF_SUPERADMIN` ga cheklash, MFA tiketi `typ` claim, lockout `noRollbackFor`. `StartupSecretsValidator` haqiqatda ishlatiladigan property'larni tekshirsin. | P0-2..6, P1-2..7 | Repo'dagi hech bir qiymat bilan token yoki to'lov soxtalashtirib bo'lmaydi; startup secret yo'q bo'lsa yiqiladi. |
| **2** | **Tenant izolatsiyasi** — barcha controllerlarda `findByIdAndTenantId`, entity o'rniga DTO, SSE/progress autentifikatsiyasi, storage kalitlari `tenants/{id}/...`, YouTube hisobi `(tenant, google_subject)`, workerlarda tenant konteksti (`try/finally clear()`). ArchUnit qoidasi + MockMvc IDOR testlari (A tenant tokeni bilan B resursi → 404). | P0-1, P1-9,10,16,17 | Har bir tenant entity endpointi uchun avtomatik cross-tenant test qizil→yashil. |
| **3** | **Konveyerni ishchi holatga keltirish** — outbox routing + xom bayt + publisher confirms; TTL-retry navbatlari bilan haqiqiy backoff; idempotent workerlar (inputHash + unique constraint); DistributionWorker ack + videoId'ni darhol saqlash; mock'larni profilga bog'lash, QC fail-closed; yagona `failAndRefund`; parallel stage join; qisqa tranzaksiyalar; HTTP timeoutlar; FFmpeg timeout. | P0-7..10, P1-11..14,18..20 | Testcontainers (Postgres+RabbitMQ+MinIO) E2E testi: job SCRIPT→PUBLISHED; provayder xatosida DLQ + refund; redelivery dublikat yaratmaydi. |
| **4** | **Frontendni haqiqiy API'ga ulash** — barcha mock fallbacklarni olib tashlash, JobDetail'ni fetch + SSE (`EventSource` reconnect/cleanup) bilan, Error Boundary, refresh token httpOnly cookie'ga + single-flight refresh, admin sessiyasi uchun absolute lifetime. | P0-11, P1-25,26 | Backend o'chirilganda UI xato ko'rsatadi, hech qachon "muvaffaqiyat" emas; Playwright smoke testi. |
| **5** | **Deploy va kuzatuvni ishchi qilish** — multi-stage Dockerfile'lar, CI'da haqiqiy build+push, prod deploy CI'ga gate qilingan, cluster auth, ESO orqali secretlar, `|| echo` larni olib tashlash; nginx dinamik resolver + headerlar; k8s UI Deployment'lari + egress; KEDA navbat nomi, HPA'ni olib tashlash; render probe + `exec java`; actuator alohida portda; Alertmanager + mavjud metrikalarga mos alertlar; security scan bloklovchi. | P0-12, P1-1,21..24,27..29 | Toza klasterga `helm install` → barcha podlar Ready, smoke test haqiqiy `curl -f` bilan o'tadi, sinov alerti Slack/Telegram'ga yetib boradi. |

**Tavsiya etilgan tartib:** 1 → 2 (xavfsizlik, ~1–2 hafta) parallel 5 ning CI qismi bilan; keyin 3 (eng katta hajm, ~2–3 hafta); 4 va 5 ning qolgan qismi oxirida. 1 va 2 tugamaguncha tizimni hech qanday tashqi foydalanuvchiga ochmaslik kerak.
