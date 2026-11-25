-- ==============================================================================
-- KidsToon Studio — Flyway Migration V2: Indexes, Constraints & Seed Data
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- 1. Performance Indexes for Query Optimization
-- ------------------------------------------------------------------------------

-- Video Jobs
CREATE INDEX idx_video_job_status ON video_job (status);
CREATE INDEX idx_video_job_created_at ON video_job (created_at DESC);
CREATE INDEX idx_video_job_series_id ON video_job (series_id);
CREATE INDEX idx_video_job_current_stage ON video_job (current_stage);

-- Job Stage Runs (Idempotency lookups by input_hash)
CREATE INDEX idx_job_stage_run_job_id ON job_stage_run (job_id);
CREATE INDEX idx_job_stage_run_input_hash ON job_stage_run (input_hash);
CREATE INDEX idx_job_stage_run_status ON job_stage_run (status);

-- Scripts
CREATE INDEX idx_script_job_id ON script (job_id);
CREATE INDEX idx_script_language ON script (language);

-- Assets
CREATE INDEX idx_asset_job_id ON asset (job_id);
CREATE INDEX idx_asset_type ON asset (type);
CREATE INDEX idx_asset_s3_key ON asset (s3_key);
CREATE INDEX idx_asset_scene_index ON asset (scene_index);

-- YouTube Accounts & Channels
CREATE INDEX idx_youtube_account_email ON youtube_account (email);
CREATE INDEX idx_youtube_account_status ON youtube_account (token_status);
CREATE INDEX idx_youtube_channel_account_id ON youtube_channel (youtube_account_id);
CREATE INDEX idx_youtube_channel_active ON youtube_channel (active);

-- Distribution Targets (Publishing & Queue Queries)
CREATE INDEX idx_dist_target_job_id ON distribution_target (job_id);
CREATE INDEX idx_dist_target_channel_id ON distribution_target (channel_id);
CREATE INDEX idx_dist_target_status ON distribution_target (status);
CREATE INDEX idx_dist_target_publish_at ON distribution_target (publish_at) WHERE status = 'SCHEDULED';
CREATE INDEX idx_dist_target_yt_video_id ON distribution_target (youtube_video_id);

-- Playlists & Publish Slots
CREATE INDEX idx_playlist_channel_id ON playlist (channel_id);
CREATE INDEX idx_publish_slot_channel_id ON publish_slot (channel_id, active);

-- Quota Tracking (Pacific midnight lookup)
CREATE INDEX idx_quota_usage_project_date ON quota_usage (gcp_project_id, usage_date_pt);

-- Cost Ledger
CREATE INDEX idx_api_cost_ledger_job_id ON api_cost_ledger (job_id);
CREATE INDEX idx_api_cost_ledger_at ON api_cost_ledger (at DESC);

-- Comment Moderation Cache
CREATE INDEX idx_comment_cache_channel_id ON comment_cache (channel_id);
CREATE INDEX idx_comment_cache_video_id ON comment_cache (video_id);
CREATE INDEX idx_comment_cache_status ON comment_cache (moderation_status);

-- Analytics
CREATE INDEX idx_analytics_channel_id ON analytics_snapshot (channel_id);
CREATE INDEX idx_analytics_video_id ON analytics_snapshot (youtube_video_id);
CREATE INDEX idx_analytics_date ON analytics_snapshot (date DESC);

-- Audit Log (High volume queries by time and actor)
CREATE INDEX idx_audit_log_at ON audit_log (at DESC);
CREATE INDEX idx_audit_log_entity ON audit_log (entity_type, entity_id);
CREATE INDEX idx_audit_log_actor ON audit_log (actor_id);

-- Notifications
CREATE INDEX idx_notification_user_unread ON notification (user_id, read_at) WHERE read_at IS NULL;

-- Outbox Messages (High frequency poller index)
CREATE INDEX idx_outbox_status_created ON outbox_message (status, created_at) WHERE status = 'PENDING';

-- ------------------------------------------------------------------------------
-- 2. Seed Baseline Data: Style Presets & Initial Admin User
-- ------------------------------------------------------------------------------

-- Seed Style Preset 1: 3D Cute Cartoon (Pixar-like)
INSERT INTO style_preset (
    id, name, image_style_suffix, negative_prompt, music_style, motion_style, aspect_defaults
) VALUES (
    'a0000000-0000-0000-0000-000000000001',
    'Yorqin 3D Multfilm (Cute Pixar Style)',
    '3D animation style, Pixar style render, vibrant bright colors, soft rounded edges, expressive cute cartoon eyes, studio lighting, octane render, 8k, joyful toddler friendly atmosphere',
    'ugly, deformed faces, extra limbs, terrifying, realistic humans, dark, eerie, text, logo, watermark, blur, grainy, low resolution, sharp teeth',
    'Upbeat playful preschool kids nursery rhyme, joyful acoustic guitar, bells, cheerful synthesizer, warm cartoon sounds',
    'smooth playful animation, cheerful bounce, expressive facial emotions, gentle camera zoom',
    '{"16:9": {"width": 1920, "height": 1080}, "9:16": {"width": 1080, "height": 1920}, "1:1": {"width": 1080, "height": 1080}}'
) ON CONFLICT DO NOTHING;

-- Seed Style Preset 2: 2D Flat Vector Storybook
INSERT INTO style_preset (
    id, name, image_style_suffix, negative_prompt, music_style, motion_style, aspect_defaults
) VALUES (
    'a0000000-0000-0000-0000-000000000002',
    'Klassik 2D Bolalar Kitobi (Vector Storybook)',
    'Clean 2D vector children illustration, bold friendly outlines, pastel and saturated happy colors, modern flat storybook art style, highly engaging for preschoolers',
    'photorealistic, creepy, realistic monsters, blood, horror, text, watermarks, grainy, noisy, complex messy background',
    'Acoustic piano, marimba, cheerful whistling, fun rhythmic clapping, baby preschool melody',
    'clean 2D cutout motion, subtle character nod and blink, sliding pan',
    '{"16:9": {"width": 1920, "height": 1080}, "9:16": {"width": 1080, "height": 1920}, "1:1": {"width": 1080, "height": 1080}}'
) ON CONFLICT DO NOTHING;

-- Seed Series 1: Quvnoq Mashinalar (Happy Cars)
INSERT INTO series (
    id, name, description, default_style_id, default_language, playlist_strategy
) VALUES (
    'b0000000-0000-0000-0000-000000000001',
    'Quvnoq Mashinalar',
    'Kichkintoylar uchun quvnoq rangli mashinalar, traktorlar va samolyotlar haqidagi musiqiy sarguzashtlar',
    'a0000000-0000-0000-0000-000000000001',
    'uz',
    'SERIES_PER_LANGUAGE'
) ON CONFLICT DO NOTHING;

-- Seed Default Admin User: admin@kidstoon.uz
-- Default password: KidstoonAdmin2026!
-- Hash generated with Argon2id ($argon2id$v=19$m=65536,t=3,p=1$...)
INSERT INTO app_user (
    id, email, password_hash, display_name, role, locale, active
) VALUES (
    'c0000000-0000-0000-0000-000000000001',
    'admin@kidstoon.uz',
    '$argon2id$v=19$m=65536,t=3,p=1$Z2l6bW9zYWx0MTIzNDU2Nw$qC9LkJF6Zt2K7z+QeN1iU6+L3f2+pY5g2k8jK9xV1m0',
    'Bosh Administrator',
    'ADMIN',
    'uz',
    TRUE
) ON CONFLICT (email) DO NOTHING;
