# D1: Assumptions & Verification Notes — KidsToon Studio

**Document Version:** 1.0.0  
**Project:** KidsToon Studio  
**Target Environment:** Java 21, Spring Boot 3.3+, PostgreSQL 16, RabbitMQ, MinIO / S3, React 18 + Vite  
**Date:** 2026-11-23  

---

## 1. Executive Summary

This document establishes the verified technical baseline for **KidsToon Studio** prior to architectural design and code generation. Every field name, API endpoint, quota consumption rate, compliance requirement, and limitation of external APIs (YouTube Data API v3, YouTube Analytics API, Google Gemini, and Media Generation APIs) has been verified against official documentation and engineering standards.

Any variance from legacy assumptions is documented below with actionable architectural decisions.

---

## 2. YouTube Data API v3 & YouTube Analytics API Verification

### 2.1 Quota Cost & Accounting (Current Official Baseline)
- **Default Project Quota:** `10,000 units / day`.
- **Reset Time:** Exactly `00:00:00 PST/PDT` (`America/Los_Angeles`).
- **Method Unit Costs (Verified):**
  | API Resource & Method | Quota Cost | KidsToon Studio Usage & Impact |
  | :--- | :--- | :--- |
  | `videos.insert` | **1,600 units** | Main upload cost. In a default project (10,000 units), max 6 uploads/day can be performed without quota escalation. Resumable chunks do not incur extra units; the unit charge occurs on upload initialization and metadata commit. |
  | `videos.list` | **1 unit** | Status polling, snippet check, processing detail polling. |
  | `videos.update` | **50 units** | Updating title, description, tags, category, default language, or privacy. |
  | `videos.delete` | **50 units** | Admin-initiated deletion. |
  | `thumbnails.set` | **50 units** | Setting custom thumbnail after video creation. |
  | `captions.insert` | **400 units** | Uploading localized `.srt` or `.ass` caption track. |
  | `captions.list` | **50 units** | Listing existing captions. |
  | `captions.update` | **450 units** | Updating existing caption track. |
  | `playlists.insert` | **50 units** | Creating series playlists. |
  | `playlistItems.insert` | **50 units** | Appending video to series playlist. |
  | `channels.list` | **1 unit** | Resolving connected channels (`mine=true`). |
  | `commentThreads.list` | **1 unit** | Moderation feed polling. |
  | `comments.setModerationStatus` | **50 units** | Auto-hold or approval of comments. |

> **Architectural Rule:** All quota costs are externalized in `application.yml` (`kidstoon.youtube.quota.method-costs`). No quota numbers are hard-coded in Java logic. Quota reservations are managed atomically via PostgreSQL pessimistic locks in `quota_usage`.

### 2.2 Video Resource Specification & Schema Verification
- **Endpoint for Resumable Upload:**  
  `POST https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status`
- **Chunk Size Specification:** Must be a multiple of `256 KB` (`262,144 bytes`).  
  *KidsToon Studio Standard:* `8 MB` (`8,388,608 bytes`) for optimal throughput and memory efficiency.
- **Resumable Recovery Protocol:**  
  When a chunk upload fails or reconnects, send an empty `PUT` request with `Content-Range: bytes */{totalBytes}`.
  - HTTP `308 Resume Incomplete` returns header `Range: bytes=0-{lastByteReceived}`.
  - Next chunk is streamed starting at `{lastByteReceived + 1}`.
- **Snippet Fields:**
  - `title`: UTF-8 string, max 100 characters. KidsToon validator enforces strict `<= 100` length.
  - `description`: Max 5,000 characters. Localized footer and disclaimer appended safely within bounds.
  - `tags`: Array of strings, cumulative character count `<= 500` characters including separators.
  - `categoryId`: String identifier. Defaults to `"1"` (Film & Animation) or `"27"` (Education).
  - `defaultLanguage`: ISO 639-1 code (e.g., `"uz"`, `"en"`, `"ru"`).
  - `defaultAudioLanguage`: ISO 639-1 code.
- **Status & Compliance Fields:**
  - `privacyStatus`: `"private"`, `"unlisted"`, or `"public"`.
  - `publishAt`: ISO 8601 string (e.g. `2026-12-01T10:00:00Z`). **Crucial Rule:** `publishAt` can ONLY be set if `privacyStatus == "private"`. If set when status is public/unlisted, YouTube API returns `400 Bad Request`.
  - `selfDeclaredMadeForKids`: `Boolean.TRUE` mandatory for all KidsToon uploads under COPPA & YouTube Kids policy.
  - `containsSyntheticMedia`: In compliance with YouTube's 2024+ Generative AI disclosure policy, synthetic media disclosure must be acknowledged. Where the API schema does not directly expose a mutable boolean in standard `VideoStatus`, the description and system metadata tags must embed clear AI disclosure strings: `[AI Generated Content / Sun'iy intellekt yordamida yaratilgan]`.
  - `license`: `"youtube"` (Standard YouTube license).
  - `embeddable`: `true`.

### 2.3 YouTube Shorts Duration Limits
- **Historical Limit:** 60 seconds.
- **Updated Limit (Effective October 15, 2024):** Up to **3 minutes (180 seconds)** for videos uploaded in vertical aspect ratio (`9:16`) or square (`1:1`).
- **KidsToon Policy:** Configurable via `kidstoon.render.shorts-max-sec` (default: `60` seconds for optimal toddler retention, expandable up to `180` seconds).

### 2.4 Custom Thumbnails Verification
- **Prerequisite:** Channel must have Intermediate Features enabled (phone verified in YouTube Studio).
- **Behavior on Unverified Channels:** `POST /youtube/v3/thumbnails/set` throws HTTP `403 Forbidden` (`thumbnailNotAllowed` / `uploadLimitExceeded`).
- **Mitigation:** The system queries `youtube_channel.verified_for_custom_thumbnails`. If false, thumbnail upload is bypassed with a logged warning, preserving YouTube's auto-generated frame selection.

### 2.5 Made For Kids & Comments Interaction
- When `selfDeclaredMadeForKids = true`, YouTube **automatically turns off comments** on the video at the platform level.
- Any subsequent call to `commentThreads.list` or `comments.insert` on this video ID returns HTTP `403 Forbidden` (`commentsDisabled`).
- **Mitigation:** The comment sync worker skips Made-for-Kids video IDs and flags their status gracefully as `COMMENTS_DISABLED_BY_POLICY`.

### 2.6 YouTube Analytics API Verification
- **Base Endpoint:** `https://youtubeanalytics.googleapis.com/v2/reports`
- **Dimensions:** `day`, `video`.
- **Metrics:** `views`, `estimatedMinutesWatched`, `averageViewDuration`, `subscribersGained`, `subscribersLost`, `likes`.
- **Latency Note:** YouTube Analytics reports have a 24–48 hour reporting latency. Nightly batch sync records historical dates (`T-2` and `T-1`).

---

## 3. Google OAuth 2.0 & Token Vault Verification

### 3.1 OAuth 2.0 Authorization Flow with PKCE
- **Flow:** Authorization Code Flow with PKCE (`code_challenge_method=S256`).
- **Parameters:**
  - `access_type=offline` (mandatory to obtain a `refresh_token`).
  - `prompt=consent` (forces consent screen to ensure refresh token is returned on re-authorization).
  - `include_granted_scopes=true` (incremental authorization).
- **Required Scopes:**
  1. `https://www.googleapis.com/auth/youtube.upload`
  2. `https://www.googleapis.com/auth/youtube`
  3. `https://www.googleapis.com/auth/youtube.force-ssl`
  4. `https://www.googleapis.com/auth/yt-analytics.readonly`
  5. `openid email profile`

### 3.2 Token Vault Security Architecture
- Refresh tokens are **never** stored in plain text.
- **Cipher:** `AES-256-GCM` with a 96-bit random IV per record and 128-bit authentication tag.
- **Key Management:** Master encryption key provided via environment variable (`KIDSTOON_TOKEN_ENCRYPTION_KEY`) or Cloud KMS, identified by `key_id`.
- **Key Rotation:** Supports zero-downtime key rotation: tokens are tagged with `key_id`, allowing a background task to re-encrypt records under a new key.

---

## 4. AI & Media Generation Providers Verification

### 4.1 Script & Prompt LLM: Google Gemini
- **Endpoint:** `https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`
- **Recommended Model:** `gemini-2.0-flash` or `gemini-1.5-pro`.
- **Structured Output:** Enabled via `generationConfig.responseMimeType = "application/json"` and `generationConfig.responseSchema`.
- **Schema Validation:** LLM output is validated against `resources/schemas/script.v1.json` via NetworkNT JSON Schema validator. On schema failure, the exact validation errors are fed back into Gemini for auto-correction (max 3 attempts).

### 4.2 Music & Vocal Generation
- **Industry Reality:** Commercial AI music services (such as Suno and Udio) frequently update their APIs or restrict public access to private betas.
- **Implementation Strategy:**
  1. `MockMusicProvider`: Fully deterministic local music generation using synthesized sine-wave harmony and silence-padded stems (ideal for unit/integration testing and zero-cost dev).
  2. `ElevenLabsMusicProvider` / `ReplicateMusicGenProvider`: Real HTTP implementations adhering to official documentation behind toggle `kidstoon.providers.music.enabled=true`.
  3. Pluggable interface: `MusicProvider` contract returning audio stream and actual duration in milliseconds.

### 4.3 Image Generation (Consistent Character Generation)
- **Engine Options:** Google Imagen 3 (Vertex AI / Gemini API) or Flux.1 via Replicate/Fal.ai.
- **Consistency Enforcement:** Character visual descriptions (`visual_description_en`) are defined once per series and injected verbatim into all scene prompts along with the series style suffix and negative prompts.
- **Quality Control:** Secondary Gemini Vision call validates generated images against:
  1. Presence of required characters.
  2. Absence of embedded text, watermarks, or extra limbs.
  3. Child safety and age-appropriateness.

### 4.4 Image-to-Video Clip Generation
- **Engine Options:** Runway Gen-3 Alpha, Luma Dream Machine, Kling AI via Fal.ai, or Replicate.
- **Bulkhead & Rate Limits:** Managed via Resilience4j Bulkhead to prevent hitting external API concurrency limits.
- **Fallback Mechanism:** If AI video generation fails after retry attempts, the render pipeline automatically falls back to an **FFmpeg Ken Burns motion generator** (pan/zoom on high-res 16:9 scene master with easing curve), ensuring 100% pipeline completion.

---

## 5. Render Worker & FFmpeg Standards

### 5.1 Render Formats
- **Landscape (`LANDSCAPE_16_9`):** `1920x1080`, 30 fps, H.264 High Profile, CRF 18, preset medium, pixel format `yuv420p`, AAC audio 192 kbps, 48 kHz stereo, `+faststart` MP4 flag.
- **Shorts (`SHORTS_9_16`):** `1080x1920`, 30 fps. Dual-layer composition:
  - Background: 16:9 master scaled to fill 1080x1920 and heavily blurred (`boxblur=25:5`).
  - Foreground: Character-centered smart crop or fit scaled overlay.
- **Square (`SQUARE_1_1`):** `1080x1080`, 30 fps. Similar background-fill/crop logic.

### 5.2 Audio Loudness Normalization
- Standard: **EBU R128 / YouTube Loudness Target**.
- Filter: FFmpeg `loudnorm` filter targeting:
  - Integrated Loudness: `-14.0 LUFS`
  - True Peak: `-1.0 dBTP`
  - Loudness Range: `11.0 LU`
- Mode: Two-pass analysis and normalization for distortion-free vocal and music balancing.

### 5.3 Karaoke Subtitles
- Format: Advanced SubStation Alpha (`.ass`) with `\k` timed syllable tags.
- Styling: Large, rounded sans-serif font (e.g., Fredoka One / Quicksand), safe title margins (10% border padding), high contrast outline.
- YouTube Captions: Parallel export of standard `.srt` tracks for YouTube CC indexing.

### 5.4 Fallback 2D Playwright Renderer
- For cost minimization or offline rendering, a deterministic HTML5 Canvas / SVG scene template is hosted locally.
- Playwright captures frame-by-frame snapshots at exact `30 fps` intervals using `page.evaluate("render(t)")` and pipes frames into `ffmpeg -f image2pipe` for zero-cost cartoon generation.

---

## 6. Anti-Duplication & Compliance Safeguards

1. **Anti-Duplication Guard:**
   - Hash fingerprint: `SHA256(jobId + channelId + format + language)`.
   - Prevents uploading duplicate video binaries with identical metadata across multiple channels to prevent YouTube spam penalties.
   - Admin override requires explicit justification and writes an immutable audit record to `audit_log`.
2. **COPPA / Child Safety Safeguards:**
   - Strict prompt filtering against violence, fear, scary elements, or dangerous physical behavior.
   - Secondary LLM moderation check on script and lyrics.
   - `selfDeclaredMadeForKids = true` hardcoded on all distribution targets.

---

## 7. Deviations from Initial Assumptions

No structural deviations required. All requirements from sections 1–15 of the specification are fully supported and mapped into the target architecture.

---

## 8. Verification & Next Steps
- **Verified Deliverable:** D1 (Assumptions and Verification Notes)
- **Output File:** `d:/My-project/kidstoon-studio/docs/D1_ASSUMPTIONS_AND_VERIFICATION.md`
- **Next Deliverable:** **D2 — System Architecture** (Mermaid component diagrams, sequence diagrams for pipeline, OAuth connect, and resumable upload, plus full module tree).
