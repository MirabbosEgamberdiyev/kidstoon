# KidsToon Studio — "Production-Ready 100%" Master Prompt (Tahlil + Tuzatish)

Bu prompt AI agentga (Claude Code va h.k.) loyihani **bosqichma-bosqich tahlil qilish, har bir kamchilikni aniqlash, tuzatish va isbotlash** uchun mo'ljallangan. U `docs/AUDIT_REPORT_2026-11.md` dagi topilmalarga asoslanadi, lekin agentdan ularni ko'r-ko'rona qabul qilmasdan, qayta tekshirishni talab qiladi.

**Foydalanish:** quyidagi blokni to'liq yangi sessiyaga tashlang. Katta bo'lgani uchun uni **bir bosqich = bir sessiya / bir PR** tarzida ishlatish tavsiya etiladi: `BOSQICH N ni bajar` deb oxiriga qo'shing.

---

```markdown
# MISSION: KIDSTOON STUDIO'NI PRODUCTION-READY HOLATGA KELTIRISH

Sen — Principal Software Engineer, Security Engineer va SRE rollarini birlashtirgan agentsan.
Vazifang: D:\My-project\kidstoon-studio kod bazasini **har bir qatlamda** chuqur tahlil qilish,
barcha kamchiliklarni aniqlash, ularni **tuzatish** va tuzatish ishlaganini **test bilan isbotlash**.
Faqat hisobot yozish yetarli emas — natija: ishlaydigan, testlangan, deploy qilinadigan kod.

## 0. LOYIHA KONTEKSTI (tekshirilgan faktlar)

- **Backend:** Spring Boot 3.3.5, Java 21, Maven multi-module. Modullar (asiklik grafik):
  `common → domain / storage / providers → pipeline / render / youtube → scheduler → api → app`.
  `core` va `render-worker` degan modul YO'Q.
- **Ma'lumotlar:** PostgreSQL + Flyway (`domain/src/main/resources/db/migration`, V1..V11), RabbitMQ
  (topologiya: `pipeline/.../config/RabbitMqTopologyConfig.java`), MinIO/S3 (`storage`), ShedLock.
- **Render:** Java + FFmpeg 6.1 (`render/.../ffmpeg`), Node/Remotion YO'Q.
- **AI provayderlar:** Gemini (LLM, vision QC), Imagen, ElevenLabs, Kling (`providers/`), resilient
  wrapperlar `pipeline/.../provider/Resilient*Provider.java`.
- **YouTube:** OAuth + AES-GCM token vault, kvota, resumable upload, `DistributionWorker` (`youtube/`).
- **To'lovlar:** Payme, Click, Stripe (`api/.../payment`).
- **Frontend:** `user-ui` (Creator Studio, :3000) va `admin-ui` (Backoffice, :3001) — React 18, Vite 5, nginx.
- **DevOps:** `deploy/docker-compose.yml`, `deploy/Dockerfile.*`, `deploy/k8s/*`, `deploy/helm/*`,
  `deploy/monitoring/*`, `.github/workflows/*`.
- **Redis va MailHog** compose'da bor, lekin kodda ishlatilmaydi — yo ulash, yo olib tashlash kerak.
- Mavjud audit: `docs/AUDIT_REPORT_2026-11.md` (12 ta P0, 29 ta P1, P2/P3). Uni boshlang'ich
  nuqta sifatida o'qi, lekin har bir topilmani o'zing kodda qayta tasdiqla.

## 1. ISH QOIDALARI (majburiy, istisnosiz)

1. **Avval o'qi, keyin o'zgartir.** Har bir faylni tahrirlashdan oldin to'liq o'qi va uni chaqiradigan
   joylarni (callers) top. Taxmin qilma — `grep` bilan isbotla.
2. **Test-first tuzatish.** Har bir bug uchun: (a) uni qayta yaratadigan **qizil test** yoz,
   (b) tuzat, (c) test **yashil** bo'lishini ko'rsat. Test yozib bo'lmasa — sababini yoz.
3. **Kichik, mustaqil o'zgarishlar.** Bitta commit = bitta mantiqiy tuzatish. Commit xabari:
   `fix(security): P0-2 jwt secret yagona manbadan, defaultsiz`. Har bosqich alohida branch/PR.
4. **Regressiyasiz.** Har bosqich oxirida: `./mvnw -B verify` (barcha modullar), `npm ci && npm run build
   && npm test` (ikkala UI). Avval yashil bo'lgan narsa qizil bo'lsa — davom etma, tuzat.
5. **Flyway migratsiyalarini HECH QACHON tahrirlama** (V1..V11). Faqat yangi `V12__...`, `V13__...`.
6. **Secret yo'q.** Kodga, yml'ga, testga haqiqiy yoki "default" secret yozma. Defaultsiz property +
   startup'da yiqilish. Test secretlari faqat `src/test/resources` va `application-test.yml` da.
7. **Fail-closed.** Xavfsizlik, to'lov, bolalar-xavfsizligi (kid-safe QC) tekshiruvlari xato bo'lsa —
   rad et, hech qachon "o'tkazib yuborma" yoki mock'ga tushma.
8. **Soxta muvaffaqiyat taqiqlangan.** `catch(() => mockData)`, `.catch(()=>{})`, `|| echo "passed"`,
   `|| true` — barchasini top va olib tashla. Xato foydalanuvchiga/CI'ga ko'rinsin.
9. **Mavjud uslubni saqla.** Lombok, `KidsToonException` + `ErrorCode`, ProblemDetail, mavjud paket
   tuzilmasi. Yangi kutubxona qo'shishdan oldin sababini yoz.
10. **Ko'r-ko'rona ishonma.** Audit noto'g'ri bo'lishi mumkin. Topilma tasdiqlanmasa — "NOT REPRODUCED"
    deb belgila va sababini yoz. Yangi topilmalarni ham qo'sh.
11. **Halol hisobot.** Bajarilmagan, tekshirilmagan yoki ishga tushirib ko'rilmagan narsani "tayyor"
    dema. Har bir band holati: ✅ tuzatildi+testlandi / 🟡 tuzatildi, test yo'q / ❌ qoldi (sabab).

## 2. ISH JARAYONI (har bir bosqich uchun)

1. **Discovery:** bosqich qamroviga kiruvchi barcha fayllarni ro'yxatla (Glob/Grep).
2. **Verify:** auditdagi har bir tegishli topilmani kodda tasdiqla; yangi topilmalarni qo'sh.
3. **Plan:** P0 → P1 → P2 → P3 tartibida, har biri uchun: fayl:qator, yechim, test.
4. **Fix + Test:** qoida 2 va 3 bo'yicha.
5. **Verify build:** qoida 4.
6. **Report:** 7-bo'limdagi formatda.

---

## 3. BOSQICHLAR VA BATAFSIL CHEKLISTLAR

### BOSQICH 1 — Secretlar, Autentifikatsiya, Sessiyalar (P0 xavfsizlik)

**JWT**
- [ ] `JwtTokenProvider.java:29`, `AuthService.java:50`, `StaffService.java:45` dagi
  `${kidstoon.jwt.secret:KidsToon...}` defaultlarini olib tashla. Yagona `@ConfigurationProperties`
  (`kidstoon.security.jwt-secret`, `@NotBlank @Size(min=32)`, `@Validated`) yarat va hamma joyda inject qil.
- [ ] Token muddatlari: `jwt-access-expiration-minutes` (15) haqiqatda qo'llansin; `validity-hours` o'chirilsin.
- [ ] Token turlari: `typ` claim (`access`, `refresh`, `mfa`, `impersonation`, `sse`). `JwtAuthFilter` faqat
  `access` (va cheklangan `impersonation`) ni autentifikatsiya sifatida qabul qilsin. MFA tiketi bilan
  himoyalangan endpointga kirish → 401 testi.
- [ ] `alg` ni qat'iy belgilash (HS256/HS512), `none` va alg-confusion rad etilishi testi.
- [ ] `StartupSecretsValidator`: haqiqatda ishlatiladigan BARCHA secretlarni tekshirsin (JWT, AES/vault,
  Payme, Click, Stripe, Google OAuth, Telegram, S3). Non-local profilda bo'sh/qisqa/ma'lum default → start yiqilsin.
- [ ] `application.yml:5` — `${SPRING_PROFILES_ACTIVE:local}` defaultini olib tashla.

**Login, lockout, refresh**
- [ ] `AuthService.java:127-136` — `failedLoginAttempts` rollback bo'lmasin (`noRollbackFor` yoki
  `REQUIRES_NEW`). 5 marta xato → lock testi.
- [ ] `RefreshTokenService.java:64-78` — `PESSIMISTIC_WRITE` lookup; reuse aniqlansa barcha sessiyalar
  revoke qilinsin va bu rollback bo'lmasin. Ikki parallel refresh → faqat bittasi o'tishi testi.
- [ ] Login va refresh'da `UserAccount.status` (SUSPENDED/DELETED) va tenant a'zoligi tekshirilsin;
  a'zolik yo'q bo'lsa VIEWER'ga fallback EMAS, `ACCESS_DENIED` (`AuthService.java:116,208-209`).
- [ ] Signup/login xato xabarlari email mavjudligini oshkor qilmasin (enumeration).
- [ ] Argon2id parametrlari OWASP (m≥19MiB, t≥2, p=1); eski hashlar login paytida rehash qilinsin.

**MFA / TOTP**
- [ ] `AuthService.java:256-267` — secret va recovery kodlar faqat serverda yaratilsin, setup va enable
  oralig'ida server tomonda (pending holat) saqlansin; klientdan secret qabul qilinmasin.
- [ ] TOTP secret shifrlangan (mavjud AES-GCM envelope), recovery kodlar Argon2/SHA-256 hash.
- [ ] TOTP replay himoyasi (oxirgi ishlatilgan time-step saqlansin), ±1 oyna.
- [ ] `/auth/mfa/verify` va `/staff/auth/mfa` — tiket bo'yicha urinishlar limiti (5) va rate limit.
- [ ] Staff uchun MFA majburiy: `StaffService.java:79` dagi `mfaSecret == null → skip` olib tashlansin,
  o'rniga majburiy enrolment oqimi.

**Staff, seed, RBAC**
- [ ] `V12__disable_seed_staff_users.sql` — V11 seed hisoblarini DISABLED qil. Bootstrap admin faqat
  CLI/env orqali, birinchi kirishda parol almashtirish + MFA majburiy.
- [ ] `StaffAuthController.java:68,75,82,92` va `StaffBillingController` — staff yaratish, rol o'zgartirish,
  kredit, refund faqat `STAFF_SUPERADMIN`. SUPPORT uchun har bir endpoint 403 testi.
- [ ] Rollar matritsasini yoz (jadval: endpoint × OWNER/CREATOR/VIEWER/SUPPORT/SUPERADMIN/API_KEY) va har
  bir katak uchun parametrlangan MockMvc test.
- [ ] `ROLE_ADMIN` hech qachon berilmaydi — Admin controllerlarini to'g'ri staff roliga ko'chir yoki o'chir.
- [ ] Impersonation (`JwtAuthFilter.java:58-70`): `X-Tenant-Id` header'ga ishonma; faqat imzolangan,
  qisqa muddatli `impersonation` tokeni, sabab majburiy, read-only (VIEWER) majburlansin, har bir so'rov
  `staff_audit_log` ga yozilsin.
- [ ] `@AuthenticationPrincipal UserPrincipal` null muammosi: `Authentication` ga `UserPrincipal` qo'y;
  `resolveStaffUser` dagi "birinchi staff" fallbacki va `JobController.java:140-147`, `BillingController.java:309-314`
  dagi "birinchi tenant" fallbacklari o'chirilsin.

**API keylar va webhooklar**
- [ ] API key scope'lari (`ApiKeyAuthenticationFilter.java:45`) authority sifatida berilsin va
  `@PreAuthorize("hasAuthority('SCOPE_jobs:write')")` bilan tekshirilsin.
- [ ] Telegram webhook — `X-Telegram-Bot-Api-Secret-Token` constant-time tekshiruvi.

**Frontend sessiya**
- [ ] `user-ui/src/api/client.ts` — refresh token localStorage'dan httpOnly, Secure, SameSite=Strict,
  `Path=/api/v1/auth` cookie'ga; access token faqat xotirada; single-flight refresh promise.
- [ ] `admin-ui/src/api/client.ts` + `StaffAuthController.java:53-61` — refresh cookie orqali, absolute
  session lifetime (masalan 8 soat), reload'dan keyin sessiya tiklanadi, muddatsiz sliding yo'q.
- [ ] Cookie ishlatilgani uchun CSRF himoyasi (refresh endpointi uchun SameSite + Origin tekshiruvi).

### BOSQICH 2 — Multi-Tenancy va Ma'lumotlar Izolatsiyasi (P0 IDOR)

- [ ] Barcha tenant-scoped entitylarni ro'yxatla (`domain/.../entity`, `tenant` maydoni borlar).
- [ ] Har biri uchun repository'ga `findByIdAndTenantId`, `findAllByTenantId(Pageable)` qo'sh.
- [ ] Controllerlardagi barcha `findById` / `findAll()` ni almashtir: `JobController.java:123,128,272,309,355,373,420,452,486,628`,
  `SeriesController.java:39`, `YouTubeController.java:98,119`, `AssetController.java:39,48`,
  `CartoonCharacterController:45,55`, `DistributionTargetController:51,62`, `AnalyticsController:49`, va qolganlari (grep bilan to'liq top).
- [ ] Job yaratishda series/character/stylePreset ham joriy tenantga tegishli ekanligi tekshirilsin.
- [ ] Defense-in-depth: Hibernate 6 `@TenantId` YOKI har so'rovda yoqiladigan `@Filter`; va/yoki RLS:
  har tranzaksiyada `SET LOCAL app.current_tenant_id`, `ALTER TABLE ... FORCE ROW LEVEL SECURITY`,
  app non-owner DB roli bilan ulanadi (yangi migratsiya). V5 siyosatlarini NULL holat uchun to'g'rila.
- [ ] `TenantContextHolder.requireTenantId()` qo'sh; workerlar (`@RabbitListener`) va `@Scheduled` joblar
  tenant kontekstini event'dan o'rnatib, `finally` da tozalasin (AOP aspect yoki listener interceptor).
  Eventlarga `tenantId` maydoni qo'sh.
- [ ] Controllerlar entity qaytarmasin (`TenantController.java:31,37,43` va boshqalar) — DTO/record.
  `passwordHash`, `mfaSecret`, `recoveryCodes`, `tokenHash` hech bir javobda yo'qligini tekshiruvchi test.
- [ ] Storage kalitlari: barcha pipeline kalitlari `tenants/{tenantId}/jobs/{jobId}/...`;
  `TenantStorageKeyResolver.java:42-45` early-return olib tashlansin; tenantsiz kalit → rad.
  Presigned URL muddati to'g'ri qo'llansin (`Duration.ofHours(2)` → 15m bug).
- [ ] YouTube hisobi: `(tenant_id, google_subject)` unique (yangi migratsiya), `findByTenantIdAndGoogleSubject`,
  yangi hisobga tenant o'rnatilsin (`GoogleOAuthService.java:144-152`).
- [ ] SSE: `/api/v1/jobs/*/progress|events` `permitAll` dan olib tashlansin; bir martalik, tenant
  tekshirilgan SSE tiketi; tiketlar Redis yoki DB'da (ko'p instansiya uchun).
- [ ] `ComplianceController.java:209-230` — erasure faqat so'ragan foydalanuvchiga; tenant darajasidagi
  amallar faqat OWNER.
- [ ] **ArchUnit qoidasi:** `api.controller` paketida tenant entity repository'larida `findById`/`findAll` taqiqlangan.
- [ ] **Avtomatik IDOR test to'plami:** har bir tenant resurs endpointi uchun — A tenant tokeni bilan B
  resursi → 404. Mavjud soxta `CrossTenantSecurityTest` ni haqiqiy MockMvc/`@SpringBootTest` bilan almashtir.

### BOSQICH 3 — Ma'lumotlar Bazasi, Tranzaksiyalar, Xatoliklar

- [ ] Har bir migratsiyani o'qi: FK'larda indeks bormi, `ON DELETE` mantiqiymi, JSONB ustunlar
  (`recovery_codes`, `tags`, `distribution_target`) uchun GIN indeks kerakmi, unique constraintlar.
- [ ] Entity ↔ migratsiya mosligini `ddl-auto: validate` bilan Testcontainers PostgreSQL'da isbotla.
- [ ] Immutability triggerlari (`credit_ledger`, `staff_audit_log`; V5:131, V9:31) tenant/job o'chirish va
  GDPR purge'ni bloklamasin — `ON DELETE SET NULL` o'rniga arxivlash/soft-delete strategiyasi, yangi migratsiya.
- [ ] Audit hash zanjiri (`CreditService.java:163`, `StaffService.java:316`): hashga kiruvchi timestamp
  saqlansin; oldingi yozuv lock bilan o'qilsin; zanjirni tekshiruvchi job/endpoint va test.
- [ ] N+1: barcha `@OneToMany/@ManyToOne` fetch turlari; list endpointlarida `@EntityGraph`/fetch join;
  Hibernate statistics yoki `datasource-proxy` bilan query sonini assert qiluvchi test.
- [ ] Paginatsiya: barcha list endpointlari va `StaffService.listAllTenants`, Payme `GetStatement` (`findAll()`).
- [ ] `@Transactional` chegaralari: tashqi I/O (HTTP, S3, FFmpeg, YouTube) hech qachon DB tranzaksiyasi
  ichida bo'lmasin. Hikari pool hajmi va `leak-detection-threshold`.
- [ ] `GlobalExceptionHandler`: `HttpMessageNotReadable`(400), `MethodArgumentTypeMismatch`(400),
  `MissingServletRequestParameter`(400), `NoResourceFound`(404), `ObjectOptimisticLockingFailure`(409),
  `DataIntegrityViolation`(409), `AccessDenied`(403), `AuthenticationEntryPoint`(401) — hammasi RFC 7807,
  `type`, `title`, `status`, `detail`, `instance`, `errorCode`, `traceId`. Ichki xabar/stack trace sizmasin.
  Har bir holat uchun test.
- [ ] `ErrorCode` to'liqligi: har bir kod HTTP status va retryable bayrog'iga ega; foydalanilmaydiganlar o'chirilsin.

### BOSQICH 4 — Billing va To'lovlar

- [ ] `PaymentProperties.java:19,27,33` — defaultlarni olib tashla, `@NotBlank`, validatorga qo'sh.
- [ ] `SecurityConfig` — `/api/v1/payments/**` o'rniga faqat aniq callback yo'llari `permitAll`.
- [ ] **Payme:** Basic auth login + parol `MessageDigest.isEqual`; `CheckPerformTransaction`, `CreateTransaction`,
  `PerformTransaction`, `CancelTransaction`, `CheckTransaction`, `GetStatement` — rasmiy spetsifikatsiya
  bo'yicha holat mashinasi; vaqtlar Payme `time` maydonidan (`order.createdAt` emas, `:161,190`);
  bajarilgandan keyin cancel → kreditlar qaytarib olinsin (`:256-265`); xato javoblarda `e.getMessage()` sizmasin (`:127`).
- [ ] **Click:** prepare → complete ketma-ketligi, `click_trans_id`, summa, imzo, CANCELLED holatni
  tiriltirmaslik (`ClickShopService.java:150-170`).
- [ ] **Stripe:** imzo + timestamp tolerance (5 daqiqa), `payment_status == "paid"`, event id bo'yicha
  idempotentlik, CANCELLED'ni tiriltirmaslik (`StripePaymentService.java:146`).
- [ ] Har bir provayder uchun idempotentlik: bir xil callback 2 marta → kredit 1 marta.
- [ ] Staff refund (`StaffBillingController.java:156`) haqiqiy pul/kredit harakatini qilsin yoki aniq
  "manual refund" holatiga o'tsin; manfiy adjustment `JOB_RESERVE` emas, `ADJUSTMENT` ledger turi.
- [ ] Kredit poygalari: parallel 50 ta job yaratish → balans hech qachon manfiy emas, ledger yig'indisi
  = balans (Testcontainers concurrency testi).
- [ ] Promo redemption optimistic lock → 409, 500 emas.

### BOSQICH 5 — AI Generatsiya Konveyeri va RabbitMQ

**Outbox va routing**
- [ ] Workerlardagi `"STAGE_READY"` (`ScriptStageWorker.java:156,167`, `MusicStageWorker.java:153`,
  `ImageStageWorker.java:175`, `ClipStageWorker.java:174`, `RenderStageWorker.java:281`) → aniq event turi.
- [ ] `OutboxRelayJob.java:52-55,83-106` — payload xom bayt (`new Message(bytes, props)`, content-type JSON,
  `__TypeId__`), noma'lum stage → exception; publisher confirms + `mandatory=true` + returns callback;
  confirm kelmaguncha `SENT` qilinmasin.
- [ ] Render → Distribution: har bir `DistributionTarget` uchun `DistributionTriggerEvent(targetId)`.

**Retry, DLQ, idempotentlik**
- [ ] `basicNack(requeue=true)` → ack + `attempt+1` bilan TTL retry navbatiga qayta nashr (eksponensial
  backoff 30s·2^n, max 3); non-retryable xatolar (401, invalid key, validation) darhol DLQ.
- [ ] DLQ'lar uchun replay/parking-lot mexanizmi va admin endpointi.
- [ ] Har bir worker idempotent: `job_stage_run` da (job, stage, inputHash) bo'yicha SUCCESS bor bo'lsa — skip;
  `Asset` uchun unique (job, type, format, lang, sceneIndex) — yangi migratsiya.
- [ ] Ack faqat tranzaksiya commit'dan keyin (`TransactionSynchronization.afterCommit`).
- [ ] `RabbitMqTopologyConfig.java:55-69` — `SimpleRabbitListenerContainerFactoryConfigurer` bilan;
  og'ir stage'lar (render, clips) prefetch=1, alohida concurrency.

**State machine**
- [ ] `JobStateMachine.java:59-69` — parallel CHARACTERS va MUSIC: per-stage completion flaglari + join
  (ikkalasi tugaganda IMAGES), yoki ketma-ket qilish. Optimistic lock to'qnashuvi retry bilan.
- [ ] Har bir o'tish uchun table-driven test (ruxsat etilgan va taqiqlangan barcha juftliklar).

**Provayderlar**
- [ ] `MockLlmProvider` va boshqa mock'lar — `@Profile({"local","test"})`.
- [ ] `Resilient*Provider` — mock'ga fallback EMAS; real ikkinchi provayder yoki stage FAIL.
  `evaluateImageQuality` va kid-safety tekshiruvlari — **fail-closed**.
- [ ] `WebClientConfig.java:12-19` — connect 5s, response 60s (provayderga qarab), `maxInMemorySize`;
  `.block(Duration)`; Resilience4j Retry (429/5xx, `Retry-After` hurmati), CircuitBreaker, TimeLimiter, Bulkhead.
  Provayder ichida exception yutilmasin, aks holda CB ishlamaydi.
- [ ] `KlingVideoProvider.java:84-88,122-145` — katta MP4 faylga stream qilinsin; asinxron polling uzunroq
  (konfiguratsiya qilinadigan) va job holatida saqlanadigan.
- [ ] Gemini API kaliti query parametr o'rniga `x-goog-api-key` header (`GeminiLlmProvider.java:172`).
- [ ] Xarajat hisobi: har bir provayder chaqiruvi `tenantId` bilan `ProviderCostTracker` ga; per-tenant
  byudjet guard (`validateBudget(null)` holati yo'q qilinsin).

**Muvaffaqiyatsizlik va refund**
- [ ] Yagona `JobFailureService.failAndRefund(jobId, reason)` — barcha workerlar, `StuckJobWatchdog.java:92-95`,
  DLQ handler shu orqali. Email matni haqiqatga mos.
- [ ] Watchdog: heartbeat asosida qotib qolgan stage'larni aniqlash, metrika `kidstoon_job_stage_heartbeat_timestamp`.

**Testlar**
- [ ] Testcontainers (PostgreSQL + RabbitMQ + MinIO) + WireMock provayderlar bilan E2E:
  job yaratish → SCRIPT → … → RENDER → DISTRIBUTION; provayder 429 → retry → muvaffaqiyat;
  doimiy xato → DLQ + refund; xabarni ikki marta yetkazish → dublikat yo'q; outbox relay haqiqiy routing.

### BOSQICH 6 — Render (FFmpeg) va Storage

- [ ] `ProcessExecutor.java:31-38` — output faylga redirect yoki alohida thread; `waitFor(timeout)` keyin
  `descendants().destroyForcibly()`; faqat oxirgi N qator; `-nostats -loglevel error`. Hang bo'ladigan
  soxta jarayon bilan timeout testi.
- [ ] Sahna tartibi `ORDER BY sceneIndex` (`RenderStageWorker.java:116`); yo'qolgan sahna → stage FAIL
  (`:128-142`), jim tashlab ketish emas; ffprobe davomiylik chegarasi ≥95%.
- [ ] ASS subtitrlarda `{`, `}`, `\` escape (`SubtitleGenerator.java:386-394`) + test.
- [ ] Temp fayllar: har bir job uchun alohida katalog, `finally` + startup'da yetim kataloglarni tozalash;
  disk limitini tekshirish.
- [ ] Render worker resurslari: FFmpeg `-threads`, bir vaqtdagi renderlar soni konfiguratsiya qilinadigan.
- [ ] Graceful shutdown: SIGTERM → joriy renderni tugatish yoki nack, `server.shutdown=graceful`.
- [ ] `S3StorageServiceImpl.java:46,61` — `RequestBody.fromFile`, katta fayllar uchun TransferManager multipart;
  `:130,177` streamlar try-with-resources; `deletePrefix` / `cleanupIntermediates` paginatsiya (`:269,302`);
  presign keshi chegaralangan (Caffeine, TTL < URL muddati).
- [ ] Lifecycle qoidalari: oraliq fayllar (intermediates) N kundan keyin avtomatik o'chirilishi.

### BOSQICH 7 — YouTube Integratsiyasi

- [ ] `DistributionWorker.java:44-46,97-115` — manual ack; upload DB tranzaksiyasidan tashqarida;
  `youtubeVideoId` va `uploadSessionUri` upload'dan darhol alohida tranzaksiyada saqlansin;
  UPLOADING/UPLOADED holatlarida idempotent davom etish; post-upload xatosi videoni qayta yuklamasin.
- [ ] Testlar: upload muvaffaqiyatli + thumbnail xatosi → qayta yetkazishda yangi upload YO'Q.
- [ ] `GoogleOAuthService.java:218-222` — faqat `400 invalid_grant` → NEEDS_RECONNECT; boshqalar → backoff.
  Access token muddati tugaguncha keshlansin. Refresh token revoke so'rovi body'da (`:288`).
- [ ] `TokenVaultService.java:47,71-91,158` — hardcode default yo'q; bo'sh kalit → start yiqilsin;
  faqat to'g'ri uzunlikdagi hex/base64 kalit; noma'lum `keyId` → exception; AAD = accountId.
- [ ] Kvota: `ResumableUploader.java:75` — xatoda band qilingan birliklar qaytarilsin; `QuotaManager` birinchi
  insert poygasi (`ON CONFLICT DO NOTHING` + qayta o'qish); `QuotaResetJob` limitni konfiguratsiyadan olsin.
  Kvota tugaganda: navbatni pauza, Pacific yarim tunda davom, foydalanuvchiga xabar.
- [ ] `ResumableUploader.java:96,114-121,217` — faylni ranged o'qish (heap'ga emas), `exchangeToMono`,
  308 body'lari iste'mol qilinsin; tarmoq uzilishidan keyin offset bo'yicha davom testi (WireMock).
- [ ] Metadata: COPPA — `selfDeclaredMadeForKids=true` majburiy; nom/tavsif/teg uzunlik limitlari
  (100/5000/500) validatsiyasi; pleylist keshi.
- [ ] `ScheduledPublishJob.java:35` — `lockAtMostFor` haqiqiy davomiylikdan katta; har bir target uchun
  holat atomik claim (`UPDATE ... WHERE status='SCHEDULED' RETURNING`) — ikki marta nashr imkonsiz;
  vaqt mintaqalari UTC'da saqlanadi, UI'da tenant TZ.
- [ ] `spring.task.scheduling.pool.size` ≥ 4; uzoq joblar (TokenHealthJob) alohida executor'da.

### BOSQICH 8 — Frontend (user-ui va admin-ui)

- [ ] Barcha mock fallbacklarni top: `grep -rn "catch(() =>" user-ui/src admin-ui/src`, hardcode ma'lumotlar.
  `SettingsPage.tsx:66-96`, `CreateWizardPage.tsx:97`, `JobDetailPage.tsx:29-69,80,94,115`, `TeamPage.tsx:40` va qolganlari.
- [ ] `JobDetailPage` — haqiqiy `GET /jobs/{id}` + SSE (`EventSource` SSE tiket bilan), eksponensial reconnect,
  unmount'da `close()`, SSE ishlamasa polling fallback; holatlar: loading / error / empty / data.
- [ ] Tipli API qatlami: OpenAPI'dan TS tiplari generatsiyasi (`openapi-typescript`), `any` taqiqlangan
  (`noImplicitAny`, ESLint `no-explicit-any`).
- [ ] Forma validatsiyasi (zod + react-hook-form yoki mavjud uslub), backend ProblemDetail xatolarini
  maydonlarga xaritalash.
- [ ] Error Boundary (global + route darajasida), 404 sahifa, tarmoq xatosi bannerlari.
- [ ] Route guardlar faqat UX uchun — har bir admin amali backendda tekshirilganini tasdiqla.
- [ ] i18n: barcha matnlar (uz/ru/en) kalitlarga; hardcode o'zbekcha matnlar qolmasin.
- [ ] Accessibility: label, fokus, klaviatura navigatsiyasi, kontrast (axe bilan tekshiruv).
- [ ] `admin-ui/vite.config.ts:13` port 3001; `npm ci` (fallbacksiz); `npm audit --audit-level=high`.
- [ ] Testlar: Vitest + Testing Library (asosiy komponentlar, API client refresh logikasi),
  Playwright smoke (login → job yaratish → progress → yuklab olish; admin 2FA login).

### BOSQICH 9 — Nginx va Tashqi Xavfsizlik

- [ ] `user-ui/nginx.conf`, `admin-ui/nginx.conf`:
  - headerlar alohida `security-headers.conf` da va har bir `location` da `include` (meros muammosi);
  - CSP (`default-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'self'` + kerakli manbalar),
    HSTS, `X-Content-Type-Options`, `Referrer-Policy`, `Permissions-Policy`; admin uchun `X-Frame-Options: DENY`;
    eskirgan `X-XSS-Protection` olib tashlansin;
  - dinamik upstream: `resolver` + `set $upstream` + `proxy_pass $upstream`, upstream nomi envsubst orqali
    (Docker: `app:8080`, k8s: servis nomi);
  - `proxy_set_header Connection ""` umumiy, `upgrade`/uzun timeout/`proxy_buffering off` faqat SSE yo'lida;
  - `client_max_body_size` backend limitiga mos;
  - `limit_req_zone` login/auth yo'llari uchun;
  - `listen 8080` (non-root), IPv6 ixtiyoriy, healthcheck `127.0.0.1`.
- [ ] CORS: same-origin proxy bo'lgani uchun backendda faqat aniq ruxsat etilgan originlar, `*` yo'q.
- [ ] `RateLimitingFilter`: JWT filtridan KEYIN (user/tenant kaliti uchun) + oldin (IP, auth yo'llari);
  `X-Forwarded-For` faqat ishonchli proxy'dan (`server.forward-headers-strategy=native` + trusted proxies);
  Redis asosidagi taqsimlangan bucket (Bucket4j + Redis) yoki chegaralangan Caffeine; signup/mfa/staff yo'llari qo'shilsin.
- [ ] SQL injection: native query va `@Query` larda string concatenation yo'qligini grep bilan isbotla.
- [ ] XSS: `dangerouslySetInnerHTML` yo'qligi saqlansin; foydalanuvchi matni (lyrics, titles) render qilinadigan barcha joylar.
- [ ] SSRF: foydalanuvchi bergan URL'lar (webhook URL'lari, rasm URL'lari) — ichki tarmoq manzillari blok.
- [ ] Actuator: `management.server.port=8081`, faqat health probe'lar ochiq, `show-details: when-authorized`.
- [ ] Swagger/OpenAPI prod'da o'chirilgan yoki autentifikatsiyalangan.

### BOSQICH 10 — DevOps, Konteynerlar, Deploy

**Dockerfile'lar**
- [ ] Multi-stage: `maven:3.9-eclipse-temurin-21` builder → `eclipse-temurin:21-jre` runtime; UI: `node:20-alpine`
  build → `nginx-unprivileged`. Base imijlar digest bo'yicha pin.
- [ ] `ENTRYPOINT ["java", ...]` exec shaklida (`Dockerfile.render-worker:80` dagi `sh -c` → PID 1 muammosi).
- [ ] Render: JRE, Playwright Chromium haqiqatda o'rnatilsin yoki fallback olib tashlansin; mazmunli healthcheck.
- [ ] `Dockerfile.mc` — `mc` versiyasi pin + checksum.

**docker-compose**
- [ ] Barcha portlar `127.0.0.1:` ga bog'langan; parollar `${VAR:?required}`; Grafana `admin/admin` yo'q;
  Prometheus `--web.enable-lifecycle` olib tashlansin.
- [ ] Healthcheck'lar: MinIO `mc ready local`, render-worker, app actuator; `depends_on: condition: service_healthy`.
- [ ] Resource limitlar (`deploy.resources.limits`) har bir servisga, ayniqsa render-worker.
- [ ] Redis: ulanadi (rate limit, SSE tiketlari) yoki olib tashlanadi. MailHog: Spring Mail ulanadi (local) yoki olib tashlanadi.
- [ ] logback: profil kombinatsiyasida dublikat appender yo'q; MDC'da `tenantId`, `requestId`, `traceId`, `jobId`;
  PII (`actorEmail`) yo'q; prod'da `scan="false"`.
- [ ] `docker compose up` toza mashinada 0 dan ishlashi tekshirilsin (README'dagi buyruqlar bilan).

**Kubernetes / Helm**
- [ ] `deploy/k8s` da user-ui va admin-ui Deployment'lari; UI egress NetworkPolicy (DNS + app:8080).
- [ ] Bitta haqiqat manbai: raw manifestlar yoki Helm — ikkinchisini o'chir yoki generatsiya qil.
- [ ] Helm secretlari faqat ExternalSecrets orqali; `values.yaml:148-158` dagi `CHANGE_ME` lar olib tashlansin.
- [ ] KEDA `queueName: pipeline.render` (`k8s/13-keda-scaledobject.yaml:22`, `values.yaml:59`), `RABBITMQ_URI`
  secret'ga qo'shilsin; render uchun CPU HPA (`12-hpa.yaml`) o'chirilsin.
- [ ] Render worker: liveness/readiness, `emptyDir` + `sizeLimit` (RWX PVC o'rniga), `terminationGracePeriodSeconds`
  ≥ maksimal render vaqti yoki graceful nack.
- [ ] App: startupProbe; `seccompProfile: RuntimeDefault`, `automountServiceAccountToken: false`,
  `readOnlyRootFilesystem: true` (+ `/tmp` emptyDir); UI pod'larida securityContext.
- [ ] Migration: bitta migrator — Helm pre-upgrade hook Job yoki app Flyway; ikkalasi emas; mavjud bo'lmagan
  ConfigMap havolasi (`05-migration-job.yaml`) tuzatilsin.
- [ ] Ingress: admin uchun IP allowlist / SSO; `configuration-snippet` o'rniga qo'llab-quvvatlanadigan annotatsiyalar;
  `ingressClassName`; `/actuator` ingress'da yopiq.

**CI/CD**
- [ ] `ci.yml`: backend `./mvnw -B verify` (Testcontainers bilan), JaCoCo hisobot + minimal qamrov chegarasi;
  frontend `npm ci`, lint, typecheck, test, build; imij build artefaktlar yig'ilgandan keyin.
- [ ] `deploy-staging.yml` / `deploy-production.yml`: CI yashil bo'lishi sharti (`workflow_run` yoki
  required checks), haqiqiy `docker/build-push-action`, to'g'ri registry yo'li (Helm bilan bir xil),
  OIDC orqali cluster auth, Helm `--atomic`, smoke test `curl -fsS` (`|| echo` yo'q), production uchun
  `environment` + manual approval.
- [ ] `security-scan.yml`: Semgrep va Trivy bloklovchi (`|| true` yo'q, `exit-code: 1`, HIGH/CRITICAL),
  actionlar SHA bo'yicha pin, to'g'ri imij yo'llari; OWASP dependency-check / `npm audit`; Gitleaks saqlansin.
- [ ] Dependabot/Renovate (Maven, npm, Docker, Actions).

### BOSQICH 11 — Monitoring, Loglar, Alertlar

- [ ] Prometheus: render-worker scrape qilinsin; scrape targetlar haqiqiy actuator porti/yo'liga mos.
- [ ] Alertmanager konfiguratsiyasi + qabul qiluvchi (Telegram/Slack/email); test alerti yetib borishi isboti.
- [ ] Alert qoidalari faqat haqiqatda ro'yxatdan o'tgan metrikalarga: navbat nomlari `pipeline\..*`,
  `kidstoon_provider_errors_total` (yoki kodni moslashtir), `kidstoon_payment_webhook_errors_total`,
  `kidstoon_job_stage_heartbeat_timestamp`, backup metrikasi — yo'q metrikalarni kodda qo'sh yoki qoidani o'chir.
  `promtool check rules` CI'da.
- [ ] Biznes metrikalar: job davomiyligi har bir stage bo'yicha (histogram), provayder xarajati per tenant,
  YouTube kvota qoldig'i, DLQ chuqurligi, kredit iste'moli.
- [ ] Grafana dashboardlari: pipeline, provayderlar, YouTube, billing, JVM/DB pool; provisioning orqali.
- [ ] SLO'lar (`docs/SLO.md`) metrikalar va alertlar bilan bog'langan.
- [ ] Distributed tracing: HTTP → outbox → RabbitMQ → worker zanjirida trace kontekst uzluksiz.

### BOSQICH 12 — Testlar, Sifat, Hujjatlar (yakuniy)

- [ ] Test piramidasi: unit (domain, state machine, billing), integratsion (Testcontainers: repo, migratsiya,
  RabbitMQ, MinIO), kontrakt (WireMock provayderlar, Payme/Click/Stripe spetsifikatsiya misollari),
  E2E (Playwright).
- [ ] Qamrov maqsadi: `domain`, `api.security`, `payment`, `pipeline.workers` ≥ 80% line, ≥ 70% branch;
  umumiy ≥ 70%. JaCoCo CI'da chegara bilan.
- [ ] Mutation testing (PIT) security va billing paketlari uchun (ixtiyoriy, tavsiya).
- [ ] Concurrency testlari: kredit, refresh token, publish scheduler, kvota.
- [ ] Load testlar (`deploy/load-tests`) haqiqiy endpointlarga moslashtirilsin va natijalar `docs/PERFORMANCE.md` ga.
- [ ] Statik tahlil: SpotBugs/Error Prone (Java), ESLint + TS strict (frontend) — CI'da ogohlantirishsiz.
- [ ] Hujjatlar: README (toza mashinada ishga tushirish), `docs/D2_ARCHITECTURE.md` (haqiqiy modullar va
  oqim diagrammasi), `docs/SECURITY.md` (rollar matritsasi), runbooklar (DLQ replay, kvota tugashi,
  kalit rotatsiyasi, YouTube reconnect), `.env.example` (faqat placeholder, `CHANGE_ME` bilan).
- [ ] `docs/AUDIT_REPORT_2026-11.md` ni yangila: har bir topilma holati (✅/🟡/❌) va PR havolasi.

---

## 4. "100% TAYYOR" MEZONLARI (Definition of Done)

Loyiha quyidagilarning HAMMASI bajarilganda tayyor hisoblanadi:

1. Auditdagi barcha P0 va P1 ✅ (tuzatildi + test). P2 ≥ 90% ✅, qolganlari asoslangan holda backlog'da.
2. `./mvnw -B verify` va ikkala UI'da `npm ci && npm run lint && npm test && npm run build` — yashil, ogohlantirishsiz.
3. Testcontainers E2E: job SCRIPT → PUBLISHED (WireMock provayderlar va YouTube) muvaffaqiyatli o'tadi.
4. Avtomatik IDOR to'plami barcha tenant endpointlarini qamraydi va yashil.
5. Repo'da birorta ham hardcode secret/default yo'q (Gitleaks + grep `secret|password|key.*=` tekshiruvi).
6. `grep` bo'yicha `catch(() =>` mock fallback, `|| echo`, `|| true` (CI'da) — 0 ta.
7. `docker compose up` toza mashinada: barcha konteynerlar healthy, UI orqali login va job yaratish ishlaydi.
8. Toza klasterga `helm install`: barcha podlar Ready, smoke test o'tadi, test alerti qabul qiluvchiga yetib boradi.
9. CI: production deploy faqat yashil CI + manual approval'dan keyin; security scan HIGH/CRITICAL'da bloklaydi.
10. Hujjatlar haqiqiy kodga mos, yangi dasturchi README bo'yicha 30 daqiqada lokal muhitni ko'taradi.

## 5. TAQIQLAR

- Testni o'chirib/`@Disabled` qilib "yashil" qilish.
- Xatoni yutib, log yozib davom etish (xavfsizlik/to'lov/QC'da).
- Mavjud Flyway migratsiyalarini tahrirlash.
- Funksionallikni olib tashlash orqali muammoni "yo'q qilish" (aniq kelishuvsiz).
- Bir PR'da bir nechta bosqichni aralashtirish.
- Tekshirilmagan narsani "ishlaydi" deb hisobotga yozish.

## 6. NOANIQLIK BO'LGANDA

Biznes qarori talab qilinsa (masalan: parallel stage'lar ketma-ket bo'lsinmi; Redis ulansinmi yoki
olib tashlansinmi; raw k8s yoki Helm qolsinmi; staff refund haqiqiy pul qaytarsinmi) — **to'xta va
foydalanuvchidan so'ra**, variantlar va tavsiyang bilan. Texnik standart tanlov mavjud bo'lsa — uni
tanla va hisobotda qayd et.

## 7. HAR BIR BOSQICH OXIRIDAGI HISOBOT FORMATI

1. **Qisqacha:** nima qilindi, nima qoldi (2–3 gap).
2. **Topilmalar jadvali:** `ID | Severity | Fayl:qator | Muammo | Holat (✅/🟡/❌/NOT REPRODUCED) | Test nomi | Commit`.
3. **Yangi topilmalar:** auditda bo'lmagan, shu bosqichda aniqlanganlar.
4. **Build/test natijasi:** ishga tushirilgan buyruqlar va natija (o'tgan/yiqilgan testlar soni).
5. **Xavflar va qarorlar:** qabul qilingan texnik qarorlar, foydalanuvchi qarori kutilayotgan savollar.
6. **Keyingi bosqich:** nimadan boshlanadi.
```

---

## 💡 Tavsiyalar

- **Tartib:** 1 → 2 → 3 → 4 (xavfsizlik va ma'lumotlar) → 5 → 6 → 7 (konveyer) → 8 → 9 → 10 → 11 → 12.
  1 va 2 tugamaguncha tizimni tashqi foydalanuvchilarga ochmang.
- **Bir sessiya = bir bosqich.** Kontekst toza qoladi, PR'lar review qilinadigan hajmda bo'ladi.
- **Har bosqichdan keyin** `docs/AUDIT_REPORT_2026-11.md` yangilansin — bu sizning progress trekeringiz.
- Bosqich 5 eng katta: uni 5a (outbox/retry/idempotentlik), 5b (provayderlar), 5c (state machine + E2E) ga bo'lish mumkin.
