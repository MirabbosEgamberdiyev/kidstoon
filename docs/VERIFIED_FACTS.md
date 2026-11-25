# KidsToon Studio — Verified External Technical Facts & Reference Specifications

**Verification Date:** 2026-11-23  
**Verified By:** Principal Systems Architect & Engineering Team  
**Policy Status:** Production Enforced (All values parameterized in configuration)

---

## 1. YouTube Data API v3 & Shorts Limits

### 1.1 Video Duration Limits
- **YouTube Shorts Duration:**
  - **Standard Duration:** 60 seconds (1 minute).
  - **Expanded Duration (Effective October 15, 2024):** YouTube officially expanded YouTube Shorts to support up to 3 minutes (180 seconds) for videos with square (`1:1`) or vertical (`9:16`) aspect ratios.
  - **Configuration Key:** `kidstoon.render.shorts-max-sec: ${RENDER_SHORTS_MAX_SEC:60}` (allowed range: 15–180 seconds). Default is 60s for preschool attention spans.
  - *Official Reference:* [YouTube Help: Uploading YouTube Shorts](https://support.google.com/youtube/answer/10059070).

### 1.2 YouTube API Quota Costs (Default: 10,000 units/day per GCP project)
- `videos.insert` (video upload): **1,600 units**
- `videos.list` (query video details): **1 unit**
- `videos.update` (update title/description/tags): **50 units**
- `videos.delete`: **50 units**
- `thumbnails.set` (custom thumbnail upload): **50 units**
- `captions.insert` (upload closed captions): **400 units**
- `captions.list`: **50 units**
- `captions.update`: **450 units**
- `playlists.insert`: **50 units**
- `playlistItems.insert` (add video to playlist): **50 units**
- `channels.list`: **1 unit**
- `commentThreads.list`: **1 unit**
- `comments.setModerationStatus`: **50 units**
- `comments.insert`: **50 units**
- **Reset Schedule:** Exactly at **00:00:00 Pacific Time (PT)** (`America/Los_Angeles`).
- *Official Reference:* [Google Developers — YouTube Data API v3 Quota Calculator](https://developers.google.com/youtube/v3/determine_quota_cost).

### 1.3 Mandatory Compliance & Disclosure Fields for Every Upload
- `status.selfDeclaredMadeForKids`: `true` (Mandatory under COPPA and YouTube Kids policy).
- `status.containsSyntheticMedia`: `true` (Mandatory under YouTube’s Synthetic/Altered Content Policy introduced in November 2023 / enforced March 2024 for AI-generated animation and song).
- `status.privacyStatus`: `private`, `unlisted`, `public` (or scheduled via `status.publishAt`).
- *Official Reference:* [YouTube Creator Blog — Synthetic Media & AI Disclosures](https://support.google.com/youtube/answer/14328491).

---

## 2. Google OAuth 2.0 & Verification Requirements

### 2.1 Authorized Scopes
- `https://www.googleapis.com/auth/youtube.upload` — Resumable video file upload.
- `https://www.googleapis.com/auth/youtube` — Channel playlist and video management.
- `https://www.googleapis.com/auth/youtube.force-ssl` — Video captions and comments moderation.
- `https://www.googleapis.com/auth/yt-analytics.readonly` — Channel and video performance reporting.

### 2.2 Token Storage & Revocation Rules
- Tokens must be encrypted at rest with envelope encryption (AES-256-GCM).
- Upon user account deletion or channel disconnection, tokens must be revoked via `https://oauth2.googleapis.com/revoke` immediately and deleted from storage within 30 days.
- *Official Reference:* [Google API Services User Data Policy](https://developers.google.com/terms/api-services-user-data-policy).

---

## 3. Generative AI Providers & Model Specifications

### 3.1 Google Gemini Models
- **Standard Fast Model:** `gemini-1.5-flash` / `gemini-2.0-flash`
  - High speed, structured JSON output (`response_schema`), 1M token context window.
- **Deep Reasoning / Creative Model:** `gemini-1.5-pro`
  - Complex script orchestration, trilingual educational rhyme generation.
- **Configuration Key:** `kidstoon.providers.llm.model: ${GEMINI_MODEL:gemini-2.0-flash}`.
- *Official Reference:* [Google DeepMind — Gemini API Documentation](https://ai.google.dev/models/gemini).

---

## 4. Payment Provider Callback Protocols (Uzbekistan & International)

### 4.1 Payme (Merchant API)
- Protocol: JSON-RPC 2.0 over HTTPS.
- Authentication: HTTP Basic Auth with username `Paycom` and merchant secret key.
- Mandatory Methods:
  - `CheckPerformTransaction`: Validates amount and customer account before payment.
  - `PerformTransaction`: Charges the user and credits internal ledger.
  - `CheckTransaction`: Status polling.
  - `CancelTransaction`: Refunds or cancels transaction.
  - `GetStatement`: Daily financial reconciliation.
- Amounts: Represented in `tiyin` (1 UZS = 100 tiyin).

### 4.2 Click (Shop API)
- Protocol: URL-encoded HTTP POST callbacks.
- Actions:
  - `action = 0` (`Prepare`): Verifies recipient and purchase parameters.
  - `action = 1` (`Complete`): Finalizes payment after customer confirmation.
- Signature Verification: MD5 digest:
  `md5(click_trans_id + service_id + SECRET_KEY + merchant_trans_id + amount + action + sign_time)`.

### 4.3 Stripe (Checkout & Webhooks)
- Protocol: REST + Webhook events (`checkout.session.completed`, `invoice.paid`, `customer.subscription.deleted`).
- Webhook Signature: `Stripe-Signature` header containing `t=<timestamp>,v1=<hmac-sha256>`. Tolerance window: 300 seconds.
