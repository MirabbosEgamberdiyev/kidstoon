# Runbook: YouTube Channel Reconnection & Invalid Grant Handling

Use this runbook when automated token refresh fails or when a channel status transitions to `NEEDS_RECONNECT`.

---

## 1. Symptoms & Root Causes
- **Symptom:** Prometheus alert `KidsToonYouTubeTokenNeedsReconnect` fires.
- **Cause:** User changed their Google password, revoked app permissions in Google account security settings, or token was unused for 6 months.

---

## 2. Operator Resolution Steps

### Step 1: Check Affected Account in Staff Console
Open Staff Admin Console (`https://admin.kidstoon.uz/channels`) or query API:
```bash
curl -H "Authorization: Bearer $STAFF_TOKEN" \
  https://api.kidstoon.uz/api/v1/staff/channels?tokenStatus=NEEDS_RECONNECT
```

### Step 2: Pause Scheduled Uploads for the Channel
To prevent repeated failed YouTube API calls and quota waste:
```bash
curl -X POST https://api.kidstoon.uz/api/v1/staff/channels/{id}/pause \
  -H "Authorization: Bearer $STAFF_TOKEN"
```

### Step 3: Trigger Reconnect Notification
The system automatically generates an in-app and email notification:
`"Google authorization expired or revoked. Please reconnect your YouTube channel."`
Creator navigates to `https://app.kidstoon.uz/app/channels` and clicks **"Qayta ulash"** (Reconnect).

### Step 4: Resume Target Uploads
Once reconnected, scheduled video targets resume automatically.
