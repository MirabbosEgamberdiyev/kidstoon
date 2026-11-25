# Runbook: AI Provider Outage & Automated Failover

Use this runbook when an upstream AI model provider (Google Gemini, OpenAI, Anthropic Claude, Suno, ElevenLabs) experiences degradation or complete outage.

---

## 1. Provider Fallback Matrix

| Pipeline Stage | Primary Provider | Tier 1 Fallback | Tier 2 Fallback |
| :--- | :--- | :--- | :--- |
| **Script Generation** | Google Gemini 1.5 Pro | Anthropic Claude 3.5 Sonnet | OpenAI GPT-4o |
| **Character & Scene Art** | Flux Schnell / Midjourney API | Stable Diffusion XL (Local/Stateless) | DALL-E 3 |
| **Music Generation** | Suno API v3 | Udio API | Pre-composed Royalty-Free Nursery Library |
| **Voiceover / TTS** | ElevenLabs Multilingual v2 | OpenAI TTS-1 HD | Edge-TTS (Local Uzbek/Russian neural voices) |

---

## 2. Operator Resolution Steps

### Step 1: Verify Provider Status
Check status dashboards:
- [Google Cloud Status](https://status.cloud.google.com)
- [OpenAI Status](https://status.openai.com)
- [ElevenLabs Status](https://status.elevenlabs.io)

### Step 2: Switch Active Provider in Staff Console
Navigate to Staff Backoffice (`https://admin.kidstoon.uz/providers`) or call management endpoint:
```bash
curl -X POST https://api.kidstoon.uz/api/v1/staff/providers/switch \
  -H "Authorization: Bearer $STAFF_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"stage": "SCRIPT", "provider": "CLAUDE", "reason": "Gemini 503 incident"}'
```

### Step 3: Monitor DLQ and Re-queue Failed Jobs
Once fallback is active, replay jobs that landed in the Dead Letter Queue:
```bash
curl -X POST https://api.kidstoon.uz/api/v1/staff/jobs/dlq/retry-all \
  -H "Authorization: Bearer $STAFF_TOKEN"
```
