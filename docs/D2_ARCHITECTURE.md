# D2: System Architecture — KidsToon Studio

**Document Version:** 1.0.0  
**Project:** KidsToon Studio  
**Target Environment:** Java 21, Spring Boot 3.3+, PostgreSQL 16, RabbitMQ, MinIO / S3, React 18 + Vite  
**Date:** 2026-11-23  

---

## 1. High-Level Component Architecture

The KidsToon Studio system is designed as a modular, event-driven monolith and worker topology. It decouples high-throughput API requests, distributed media pipeline processing, intensive FFmpeg/Playwright rendering, and YouTube API distribution via transactional outbox messaging and RabbitMQ work queues.

```mermaid
flowchart TD
    subgraph ClientLayer ["Client & Management Layer"]
        UI["React 18 Admin UI (Vite + TanStack Query + shadcn/ui)"]
        SSEClient["SSE Stream Listener (Live Job Progress)"]
    end

    subgraph APILayer ["API & Control Plane (kidstoon-api / kidstoon-app)"]
        AuthCtrl["AuthController (JWT + Argon2id)"]
        JobCtrl["JobController (REST + SSE Emitter)"]
        YTCtrl["YouTubeController (OAuth2 PKCE + Management)"]
        CalCtrl["CalendarController (Slots & Content Schedule)"]
        OutboxRelay["Transactional Outbox Relay (Spring Scheduled / Poller)"]
    end

    subgraph MessagingLayer ["Messaging & Event Bus (RabbitMQ)"]
        ExDirect["Direct Exchange: kidstoon.pipeline"]
        QScript["Q: pipeline.script (+ DLQ)"]
        QChar["Q: pipeline.characters (+ DLQ)"]
        QMusic["Q: pipeline.music (+ DLQ)"]
        QImage["Q: pipeline.images (+ DLQ)"]
        QClip["Q: pipeline.clips (+ DLQ)"]
        QRender["Q: pipeline.render (+ DLQ)"]
        QDist["Q: pipeline.distribution (+ DLQ)"]
    end

    subgraph WorkerLayer ["Pipeline & Render Workers"]
        ScriptWorker["ScriptPipelineWorker (LlmProvider)"]
        CharWorker["CharacterPipelineWorker (ImageProvider)"]
        MusicWorker["MusicPipelineWorker (MusicProvider + ffprobe)"]
        ImageWorker["ImagePipelineWorker (ImageProvider + Vision QC)"]
        ClipWorker["ClipPipelineWorker (VideoProvider + KenBurns Fallback)"]
        RenderWorker["RenderWorker (FFmpeg 6+ / Playwright 2D Engine)"]
        DistWorker["DistributionWorker (YouTube Resumable Uploader)"]
    end

    subgraph ServiceIntegrations ["External Provider Layer (kidstoon-providers)"]
        GeminiClient["Google Gemini API (Script, Vision QC, Safety Guard)"]
        MusicAPI["Music AI Provider (Mock / Official API)"]
        ImageAPI["Image AI Provider (Imagen 3 / Flux / Mock)"]
        VideoAPI["Video AI Provider (Runway / Kling / Luma / Mock)"]
        GoogleAPIClient["Google API Client (YouTube Data v3 & Analytics)"]
    end

    subgraph DataStorageLayer ["Data & Storage Layer"]
        Postgres[("PostgreSQL 16: Business State, Outbox, Tokens, Audit Log")]
        S3Storage[("S3 / MinIO: Master Assets, Scene Clips, Renders, Previews")]
    end

    UI --> AuthCtrl
    UI --> JobCtrl
    UI --> YTCtrl
    UI --> CalCtrl
    SSEClient --> JobCtrl

    JobCtrl --> Postgres
    YTCtrl --> Postgres
    JobCtrl -.->|Transactional Outbox| Postgres
    OutboxRelay -->|Read Outbox| Postgres
    OutboxRelay -->|Publish Messages| ExDirect

    ExDirect --> QScript --> ScriptWorker
    ExDirect --> QChar --> CharWorker
    ExDirect --> QMusic --> MusicWorker
    ExDirect --> QImage --> ImageWorker
    ExDirect --> QClip --> ClipWorker
    ExDirect --> QRender --> RenderWorker
    ExDirect --> QDist --> DistWorker

    ScriptWorker --> GeminiClient
    CharWorker --> ImageAPI
    MusicWorker --> MusicAPI
    ImageWorker --> ImageAPI
    ImageWorker --> GeminiClient
    ClipWorker --> VideoAPI
    DistWorker --> GoogleAPIClient

    WorkerLayer --> Postgres
    WorkerLayer --> S3Storage
    RenderWorker --> S3Storage
```

---

## 2. Sequence Diagrams

### 2.1 End-to-End Job Pipeline Sequence

The pipeline implements an explicit, state-machine driven, transactional outbox pattern. Every transition produces an idempotent state change and dispatches an event to the subsequent stage queue.

```mermaid
sequenceDiagram
    autonumber
    actor Admin as Operator / Editor
    participant API as JobController & Service
    participant DB as PostgreSQL (Job, Outbox, Audit)
    participant Relay as Outbox Relay
    participant RMQ as RabbitMQ (kidstoon.pipeline)
    participant ScriptW as Script Worker (Gemini)
    participant MediaW as Media Workers (Music/Images/Clips)
    participant RenderW as Render Worker (FFmpeg)
    participant DistW as Distribution Worker (YouTube)

    Admin->>API: POST /api/jobs (topic, language, duration, style, channels)
    API->>DB: INSERT video_job (status=PENDING), INSERT outbox_event
    API-->>Admin: 201 Created (Job DTO + SSE URL)
    Relay->>DB: Poll new outbox_event
    Relay->>RMQ: Publish StageExecutionEvent (stage=SCRIPT)
    
    RMQ->>ScriptW: Consume SCRIPT task
    ScriptW->>ScriptW: Call Gemini API (Structured JSON Schema)
    ScriptW->>ScriptW: Validate Schema & Kid-Safety Guard
    ScriptW->>DB: Save script, advance status to SCRIPT_READY, INSERT outbox
    Relay->>RMQ: Publish StageExecutionEvent (stage=CHARACTERS & MUSIC)

    RMQ->>MediaW: Generate Character Sheets, Music Stem, Scene Images, Video Clips
    MediaW->>DB: Save Assets (S3 keys, hashes), advance status to CLIPS_READY, INSERT outbox
    Relay->>RMQ: Publish StageExecutionEvent (stage=RENDER)

    RMQ->>RenderW: Consume RENDER task
    RenderW->>RenderW: FFmpeg multi-track mix (xfade, EBU R128 loudnorm, ASS karaoke)
    RenderW->>RenderW: Generate 16:9, 9:16 Shorts, 1:1, Thumbnails, Captions
    RenderW->>RenderW: ffprobe verification
    RenderW->>DB: Save Render Assets, advance status to AWAITING_APPROVAL

    Admin->>API: GET /api/jobs/{id}/previews (inspect 480p preview & metadata)
    Admin->>API: POST /api/jobs/{id}/approve (optional target metadata override)
    API->>DB: Update status to DISTRIBUTING, INSERT outbox
    Relay->>RMQ: Publish StageExecutionEvent (stage=DISTRIBUTION)

    RMQ->>DistW: Consume DISTRIBUTION task
    DistW->>DistW: Check Quota & Anti-Duplication Guard
    DistW->>DistW: Resumable Upload (8MB chunks) to YouTube Channels
    DistW->>DistW: Attach Thumbnails, Captions, Series Playlists
    DistW->>DB: Update distribution_target=PUBLISHED, video_job=COMPLETED
```

---

### 2.2 Google OAuth2 Connect & Token Vault Sequence

Connecting YouTube accounts strictly uses Authorization Code Flow with PKCE (`S256`), stores encrypted refresh tokens with `AES-256-GCM`, and proactively discovers managed channels.

```mermaid
sequenceDiagram
    autonumber
    actor Admin as Admin Operator
    participant UI as Admin UI
    participant YTCtrl as YouTubeController
    participant GoogleAuth as Google Identity Server
    participant Vault as TokenVaultService
    participant DB as PostgreSQL
    participant YTAPI as YouTube Data API v3

    Admin->>UI: Click "Connect YouTube Account"
    UI->>YTCtrl: GET /api/youtube/connect
    YTCtrl->>YTCtrl: Generate state + PKCE (verifier & challenge S256)
    YTCtrl->>DB: Persist OAuthState (nonce, expires_at=10m)
    YTCtrl-->>UI: Return Google Authorization URL with scopes & challenge
    UI->>GoogleAuth: Redirect browser to consent screen (access_type=offline, prompt=consent)
    Admin->>GoogleAuth: Grants permissions for channels
    GoogleAuth-->>UI: Redirect to callback URL with auth_code and state
    UI->>YTCtrl: GET /api/youtube/oauth/callback?code=...&state=...
    
    YTCtrl->>DB: Validate state and retrieve PKCE code_verifier
    YTCtrl->>GoogleAuth: POST /token (exchange code + code_verifier)
    GoogleAuth-->>YTCtrl: Return access_token, refresh_token, id_token, scopes
    
    YTCtrl->>Vault: Encrypt refresh_token (AES-256-GCM + random 96-bit IV)
    Vault-->>YTCtrl: ciphertext, iv, key_id
    YTCtrl->>DB: UPSERT youtube_account & oauth_token
    
    YTCtrl->>YTAPI: channels.list(mine=true, part=snippet,contentDetails,status)
    YTAPI-->>YTCtrl: Channel details (id, title, handle, thumbnails, status)
    YTCtrl->>DB: INSERT youtube_channel records (active=true)
    YTCtrl->>DB: Write audit_log(action="YOUTUBE_ACCOUNT_CONNECTED")
    YTCtrl-->>UI: Redirect to /channels?connected=true
```

---

### 2.3 Resumable Upload with Network Recovery Sequence

Uploads to YouTube Data API v3 use chunked resumable uploads with automatic network recovery, transactional progress updates, and post-upload attachments.

```mermaid
sequenceDiagram
    autonumber
    participant Worker as DistributionWorker
    participant Quota as QuotaManager
    participant S3 as StorageService (MinIO/S3)
    participant YT as YouTube Upload Gateway
    participant DB as PostgreSQL

    Worker->>Quota: Reserve 1,600 units for videos.insert
    Quota->>DB: SELECT FOR UPDATE quota_usage WHERE date = Pacific_Midnight
    Quota-->>Worker: Quota Granted
    
    Worker->>S3: Open stream for rendered video file
    Worker->>YT: POST /upload/youtube/v3/videos?uploadType=resumable (metadata in body)
    YT-->>Worker: HTTP 200 Created (Header: Location: {upload_session_uri})
    Worker->>DB: UPDATE distribution_target SET upload_session_uri, status='UPLOADING'
    
    loop Every 8MB Chunk
        Worker->>YT: PUT {upload_session_uri} (Content-Range: bytes N-M/Total)
        alt Chunk Success (Intermediate)
            YT-->>Worker: HTTP 308 Resume Incomplete (Header: Range: bytes=0-M)
            Worker->>DB: UPDATE bytes_uploaded=M+1
        else Network Drop / Timeout
            Worker->>YT: PUT {upload_session_uri} (Content-Range: bytes */Total)
            YT-->>Worker: HTTP 308 Resume Incomplete (Header: Range: bytes=0-K)
            Worker->>Worker: Rewind stream to K+1 and resume upload
        else Final Chunk
            YT-->>Worker: HTTP 200 OK (Body: Video Resource with id={youtube_video_id})
        end
    end

    Worker->>DB: UPDATE distribution_target SET youtube_video_id, status='UPLOADED'
    
    par Post-Upload Actions
        Worker->>YT: thumbnails.set (Upload 1280x720 JPEG thumbnail)
        Worker->>YT: captions.insert (Upload .srt captions per language)
        Worker->>YT: playlistItems.insert (Add to Series Playlist)
    end

    Worker->>DB: UPDATE distribution_target SET status='PUBLISHED' / 'SCHEDULED'
```

---

## 3. Maven Multi-Module Architecture & Package Structure

The project is structured under the parent artifact `kidstoon-studio` with strict boundary enforcement using **ArchUnit**.

```text
kidstoon-studio/
├── pom.xml                                   (Root Parent POM: dependency management, plugins)
├── common/                                   (Module: uz.kidstoon.common)
│   ├── src/main/java/uz/kidstoon/common/
│   │   ├── dto/                              (JobCreateRequest, VideoMetadataDto, ScriptPayloadDto)
│   │   ├── enums/                            (JobStatus, StageType, VideoFormat, PublishMode, Role)
│   │   ├── error/                            (ErrorCode, KidsToonException, ProblemDetailBuilder)
│   │   ├── events/                           (StageExecutionEvent, StageCompletedEvent, AlertEvent)
│   │   └── util/                             (JsonUtils, TimeUtils, HashUtils, ValidationUtils)
│   └── pom.xml
│
├── domain/                                   (Module: uz.kidstoon.domain)
│   ├── src/main/java/uz/kidstoon/domain/
│   │   ├── entity/                           (AppUser, VideoJob, JobStageRun, Script, Asset,
│   │   │                                      YouTubeAccount, OAuthToken, YouTubeChannel,
│   │   │                                      DistributionTarget, Playlist, PublishSlot,
│   │   │                                      QuotaUsage, ApiCostLedger, AuditLog, OutboxMessage)
│   │   ├── repository/                       (VideoJobRepository, AssetRepository, YouTubeChannelRepository,
│   │   │                                      DistributionTargetRepository, QuotaUsageRepository, etc.)
│   │   ├── state/                            (JobStateMachine, StateTransition, ValidTransitionsTable)
│   │   └── outbox/                           (OutboxService, OutboxMessageProcessor)
│   ├── src/main/resources/db/migration/      (V1__init_schema.sql, V2__indexes_and_constraints.sql)
│   └── pom.xml
│
├── storage/                                  (Module: uz.kidstoon.storage)
│   ├── src/main/java/uz/kidstoon/storage/
│   │   ├── service/                          (StorageService, S3StorageServiceImpl)
│   │   ├── model/                            (StoredAssetInfo, PresignedUrlResponse)
│   │   └── config/                           (S3ClientConfig, StorageProperties)
│   └── pom.xml
│
├── providers/                                (Module: uz.kidstoon.providers)
│   ├── src/main/java/uz/kidstoon/providers/
│   │   ├── llm/                              (LlmProvider, GeminiLlmProvider, MockLlmProvider)
│   │   ├── music/                            (MusicProvider, ElevenLabsMusicProvider, MockMusicProvider)
│   │   ├── image/                            (ImageProvider, ImagenImageProvider, MockImageProvider)
│   │   ├── video/                            (VideoProvider, KlingVideoProvider, MockVideoProvider)
│   │   ├── guard/                            (ContentSafetyGuard, PromptDenylistService)
│   │   └── config/                           (ProviderProperties, WebClientConfig)
│   ├── src/main/resources/schemas/           (script.v1.json)
│   └── pom.xml
│
├── pipeline/                                 (Module: uz.kidstoon.pipeline)
│   ├── src/main/java/uz/kidstoon/pipeline/
│   │   ├── config/                           (RabbitMqTopologyConfig, PipelineQueueProperties)
│   │   ├── dispatcher/                       (PipelineDispatcher, StageMessageListener)
│   │   └── workers/                          (ScriptStageWorker, CharacterStageWorker,
│   │                                          MusicStageWorker, ImageStageWorker, ClipStageWorker)
│   └── pom.xml
│
├── render/                                   (Module: uz.kidstoon.render)
│   ├── src/main/java/uz/kidstoon/render/
│   │   ├── ffmpeg/                           (FFmpegCommandBuilder, FilterGraphBuilder, LoudnormProcessor)
│   │   ├── subtitles/                        (AssSubtitleGenerator, SrtSubtitleGenerator)
│   │   ├── thumbnail/                        (ThumbnailCompositor, CoverImageGenerator)
│   │   ├── playwright/                       (PlaywrightFallbackRenderer, AnimationTemplateLoader)
│   │   └── worker/                           (RenderStageWorker, RenderVerificationService)
│   └── pom.xml
│
├── youtube/                                  (Module: uz.kidstoon.youtube)
│   ├── src/main/java/uz/kidstoon/youtube/
│   │   ├── auth/                             (GoogleOAuthService, PkceUtils, TokenRefreshService)
│   │   ├── vault/                            (AesGcmTokenVault, KeyRotationService)
│   │   ├── quota/                            (QuotaManager, PacificMidnightResetScheduler)
│   │   ├── upload/                           (ResumableUploader, ChunkTransferState, PostUploadProcessor)
│   │   ├── guard/                            (AntiDuplicationGuard)
│   │   ├── management/                       (ChannelManagementService, CommentModerationService,
│   │   │                                      PlaylistSyncService, VideoMetadataUpdater)
│   │   ├── analytics/                        (YouTubeAnalyticsImporter, AnalyticsReportParser)
│   │   └── error/                            (YouTubeErrorClassifier, YouTubeApiRetryPolicy)
│   └── pom.xml
│
├── scheduler/                                (Module: uz.kidstoon.scheduler)
│   ├── src/main/java/uz/kidstoon/scheduler/
│   │   ├── calendar/                         (PublishSlotMatcher, ContentCalendarService)
│   │   ├── maintenance/                      (TokenHealthJob, StuckJobWatchdog, QuotaResetJob,
│   │   │                                      StorageLifecycleCleanupJob, OutboxRelayJob)
│   │   └── config/                           (ShedLockConfig)
│   └── pom.xml
│
├── api/                                      (Module: uz.kidstoon.api)
│   ├── src/main/java/uz/kidstoon/api/
│   │   ├── config/                           (SecurityConfig, JwtAuthFilter, OpenApiConfig, CorsConfig)
│   │   ├── controller/                       (AuthController, JobController, YouTubeController,
│   │   │                                      CalendarController, AssetController, AnalyticsController,
│   │   │                                      AdminUserController, AuditLogController)
│   │   ├── sse/                              (JobProgressSseEmitterRegistry, SseBroadcaster)
│   │   └── mapper/                           (JobDtoMapper, ChannelDtoMapper, UserDtoMapper)
│   └── pom.xml
│
├── app/                                      (Module: uz.kidstoon.app)
│   ├── src/main/java/uz/kidstoon/app/        (KidsToonApplication - Spring Boot Main Runner)
│   ├── src/main/resources/                   (application.yml, application-prod.yml, logback-spring.xml)
│   └── pom.xml
│
├── admin-ui/                                 (React 18 + Vite Frontend Application)
│   ├── src/
│   │   ├── api/                              (axiosClient, queryClient, sseListener)
│   │   ├── components/                       (Navbar, Sidebar, DataTable, VideoPlayer, ScriptEditor)
│   │   ├── pages/                            (Dashboard, JobsList, JobDetail, NewJobWizard,
│   │   │                                      Channels, Calendar, Comments, Analytics, Settings, Users)
│   │   ├── i18n/                             (uz.json, en.json, ru.json)
│   │   └── App.tsx
│   ├── package.json
│   ├── tsconfig.json
│   └── vite.config.ts
│
└── deploy/                                   (Deployment Assets)
    ├── docker-compose.yml
    ├── Dockerfile.app
    ├── Dockerfile.render-worker
    ├── .env.example
    ├── helm/kidstoon-studio/
    └── k8s/
```

---

## 4. ArchUnit Architectural Boundary Rules

To prevent code degradation, architectural boundaries are enforced via `uz.kidstoon.app.architecture.ArchitectureBoundaryTest`:

1. **Domain Isolation:** `domain` depends only on `common` and external standard libraries (JPA, Hibernate, Lombok). It **never** references `api`, `pipeline`, `render`, `youtube`, or `providers`.
2. **Provider Separation:** `providers` and `youtube` never depend on `api` or `pipeline`. They only expose service interfaces that implement clean contracts defined in `domain` or `common`.
3. **API Purity:** `api` depends on `domain`, `pipeline`, `youtube`, `storage`, and `common`. It does **not** perform low-level direct database mutations or bypass services.
4. **Render Worker Isolation:** `render` operates as an independent module interacting strictly with the filesystem, `storage`, and `domain`.

---

## 5. Verification & Next Steps
- **Verified Deliverable:** D2 (System Architecture & Module Tree)
- **Output File:** `d:/My-project/kidstoon-studio/docs/D2_ARCHITECTURE.md`
- **Next Deliverable:** **D3 — Root pom.xml and all Module pom.xml files** (Compilable multi-module Maven configuration with Spring Boot 3.3+, Java 21, dependency management, and plugins).
