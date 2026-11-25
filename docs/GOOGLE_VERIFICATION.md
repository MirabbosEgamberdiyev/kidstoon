# Google OAuth 2.0 & YouTube API Services Verification Guide

This document contains the complete Google Cloud Trust & Safety verification package for **KidsToon Studio** (`uz.kidstoon.studio`), including application details, scope justifications, YouTube API Services policy adherence, and the demo video walkthrough script.

---

## 1. Application Overview

- **Application Name:** KidsToon Studio
- **Platform Category:** AI-Powered Children's Musical Animation & Video Production Studio
- **Developer / Organization:** KidsToon Studio LLC (Tashkent, Uzbekistan)
- **Target Audience:** Content creators, animators, music producers, and educational channel owners (Strictly 18+; children are audience viewers, never registered users).
- **Public Domain:** `https://app.kidstoon.uz`
- **Official Homepage:** `https://app.kidstoon.uz`
- **Privacy Policy:** `https://app.kidstoon.uz/privacy`
- **Terms of Service:** `https://app.kidstoon.uz/terms`
- **Acceptable Use & Child Safety Policy:** `https://app.kidstoon.uz/acceptable-use`
- **Support Email:** `support@kidstoon.uz` / `admin@kidstoon.uz`

---

## 2. Requested Scopes & Technical Justifications

KidsToon Studio connects to YouTube solely to publish and manage videos generated within the studio platform on behalf of authenticated channel owners.

| Scope | Category | Technical Justification |
| :--- | :--- | :--- |
| `https://www.googleapis.com/auth/youtube.upload` | Sensitive | **Required:** Allows the platform to upload rendered animation files directly to the user's YouTube channel via resumable multi-part upload (`videos.insert`). |
| `https://www.googleapis.com/auth/youtube` | Sensitive | **Required:** Sets essential video metadata upon upload: title, description, tags, playlist assignment, and privacy status (public, unlisted, private), as well as setting mandatory child safety flags. |
| `https://www.googleapis.com/auth/youtube.force-ssl` | Sensitive | **Required:** Manages channel playlists and updates video metadata over encrypted SSL connections. |
| `https://www.googleapis.com/auth/yt-analytics.readonly` | Sensitive | **Required:** Fetches aggregated channel video performance metrics (views, watch time) for videos created by KidsToon Studio to display on the creator's analytics dashboard. |
| `openid` | Non-Sensitive | Authenticates the user's Google Identity. |
| `https://www.googleapis.com/auth/userinfo.email` | Non-Sensitive | Verifies the email address associated with the connected YouTube account. |
| `https://www.googleapis.com/auth/userinfo.profile` | Non-Sensitive | Fetches channel display name and profile avatar for UI channel cards. |

### Why Narrower Scopes Are Insufficient
- `youtube.upload` alone does not allow assigning uploaded videos to playlists or setting localized multi-language metadata, which is required for KidsToon's multi-lingual cartoon pipeline.
- `yt-analytics.readonly` cannot be substituted with standard YouTube Data API v3 because Data API v3 does not expose granular watch-time and audience retention metrics.

---

## 3. Compliance with YouTube API Services Developer Policies

KidsToon Studio strictly enforces all clauses of the YouTube Developer Policies:

### 1. COPPA & Made-for-Kids Enforcement
- Every upload automatically sets:
  ```json
  "status": {
    "selfDeclaredMadeForKids": true
  }
  ```
- Video descriptions include mandatory synthetic media disclosures:
  `[AI Content Disclosure: Ushbu bolalar musiqiy multfilmi KidsToon Studio sun'iy intellekt texnologiyasi yordamida yaratilgan]`
- Comments on videos are disabled automatically by YouTube's Made for Kids policy.

### 2. Data Minimization & 30-Day Retention Rule (Policy Section III.E)
- KidsToon Studio does not store raw YouTube API data beyond 30 calendar days without active refresh.
- Automated daily cleanup task (`YouTubeDataRetentionJob`) runs at 3:00 AM UTC:
  - Purges cached channel metrics and statistics older than 30 days.
  - Purges credentials and tokens for accounts marked `REVOKED` or inactive > 30 days.
- User-initiated disconnection immediately revokes the OAuth token at Google's identity server (`https://oauth2.googleapis.com/revoke`) and deletes the encrypted token record from the database.

### 3. Display of Attribution & YouTube Branding
- All UI screens displaying YouTube metrics or channel integrations display the official YouTube logo and text "Powered by YouTube".
- The footer and onboarding screens link explicitly to:
  - [YouTube Terms of Service](https://www.youtube.com/t/terms)
  - [Google Privacy Policy](https://policies.google.com/privacy)
  - [Google Security & Permissions Settings](https://myaccount.google.com/permissions)

---

## 4. Demo Video Walkthrough Script (60–90 Seconds)

The verification review video must clearly show the Google OAuth Consent Screen with the **Client ID visibly displayed in the browser URL bar**.

| Timestamp | Screen / Visual | Voiceover / Action |
| :--- | :--- | :--- |
| **0:00 - 0:15** | KidsToon Studio Dashboard (`app.kidstoon.uz/app/channels`) | "Welcome to KidsToon Studio, an AI platform for children's musical cartoons. In this demo, we will connect a YouTube channel to publish animated videos." |
| **0:15 - 0:35** | User clicks **"YouTube kanalini ulash"** (Connect YouTube). Browser redirects to Google OAuth Consent Screen. **Zoom in on URL bar showing client_id:** `xxx.apps.googleusercontent.com` | "The creator clicks 'Connect YouTube Channel'. The user is redirected to the official Google OAuth consent screen. Notice our registered Client ID in the URL bar. The user reviews and grants permissions for YouTube video upload and channel management." |
| **0:35 - 0:48** | User approves permissions -> Redirects back to `app.kidstoon.uz/app/channels` | "Once authorized, KidsToon Studio securely exchanges the authorization code using PKCE. The channel appears in the Channels dashboard with its verified badge." |
| **0:48 - 1:10** | Creator Wizard (`app.kidstoon.uz/app/wizard`) -> Creates a video -> Reviews generated script and animation. | "The creator creates a 30-second cartoon about musical animals. Notice the platform automatically marks the video as Made for Kids and inserts synthetic media disclosures." |
| **1:10 - 1:25** | Job Detail Page (`app.kidstoon.uz/app/jobs/{id}`) -> Clicks **"Tasdiqlash va YouTube'ga yuklash"** (Approve & Publish). | "The user approves publication. The video uploads to YouTube via resumable upload. We open YouTube Studio to verify the video is live with Made for Kids set to True." |
| **1:25 - 1:35** | Channels Page -> Clicks **"Kanalni uzish"** (Disconnect Channel). | "To demonstrate revocation compliance, clicking Disconnect immediately revokes the token at Google's servers and purges all stored credentials." |

---

## 5. Contact & Support Information

- **Security & Privacy Lead:** `security@kidstoon.uz`
- **GCP Project Number / ID:** `kidstoon-studio-prod`
- **Client ID:** `782349120349-xxxxxxxxxxxxxxxxxxxxxxxx.apps.googleusercontent.com`
