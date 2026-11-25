# Runbook: YouTube API Daily Quota Exhaustion

Use this runbook when Google Cloud YouTube Data API quota units reach the daily limit (10,000 units default or project quota).

---

## 1. Symptoms & Root Causes
- **Symptom:** Prometheus alert `KidsToonYouTubeQuotaExceeded80Percent` fires or API calls fail with `HTTP 403 quotaExceeded`.
- **System Behavior:** `QuotaManager.java` automatically transitions pending uploads to `QUEUED` and suspends non-critical metadata updates.

---

## 2. Operator Resolution Steps

### Step 1: Check Current Consumption in GCP Console
Navigate to [Google Cloud Console > APIs & Services > YouTube Data API v3 > Quotas](https://console.cloud.google.com).
Identify high-cost methods (e.g. `videos.insert` = 1,600 units; `videos.list` = 1 unit).

### Step 2: Confirm Pacific Midnight Reset Time
YouTube API quotas reset at **midnight Pacific Time (PT)** (12:00 PM UTC+5 in Tashkent).
Confirm remaining time until reset via API:
```bash
curl -H "Authorization: Bearer $STAFF_TOKEN" https://api.kidstoon.uz/api/v1/staff/youtube/quota
```

### Step 3: Emergency Quota Extension (If Urgent)
If commercial SLA is at risk:
1. Submit an expedited Quota Extension Request via Google Cloud Support portal.
2. In the meantime, instruct creators that scheduled publishing will resume immediately following Pacific midnight reset.
