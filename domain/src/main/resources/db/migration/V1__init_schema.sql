-- ==============================================================================
-- KidsToon Studio — Flyway Migration V1: Initial Schema
-- PostgreSQL 16
-- All tables use UUID primary keys, audit timestamps, and optimistic locking version
-- ==============================================================================

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ------------------------------------------------------------------------------
-- 1. App Users
-- ------------------------------------------------------------------------------
CREATE TABLE app_user (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    role VARCHAR(32) NOT NULL, -- ADMIN, EDITOR, VIEWER
    locale VARCHAR(10) NOT NULL DEFAULT 'uz',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_app_user_email UNIQUE (email)
);

-- ------------------------------------------------------------------------------
-- 2. Style Presets
-- ------------------------------------------------------------------------------
CREATE TABLE style_preset (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL,
    image_style_suffix TEXT NOT NULL,
    negative_prompt TEXT NOT NULL,
    music_style VARCHAR(255) NOT NULL,
    motion_style VARCHAR(255) NOT NULL,
    aspect_defaults JSONB NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------------------------
-- 3. Series
-- ------------------------------------------------------------------------------
CREATE TABLE series (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(200) NOT NULL,
    description TEXT,
    default_style_id UUID REFERENCES style_preset(id) ON DELETE SET NULL,
    default_language VARCHAR(10) NOT NULL DEFAULT 'uz',
    playlist_strategy VARCHAR(50) NOT NULL DEFAULT 'SERIES_PER_LANGUAGE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------------------------
-- 4. Characters
-- ------------------------------------------------------------------------------
CREATE TABLE character (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    series_id UUID NOT NULL REFERENCES series(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    visual_description_en TEXT NOT NULL,
    reference_asset_id UUID, -- References asset(id) added via FK later
    seed BIGINT NOT NULL DEFAULT 42,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------------------------
-- 5. Video Jobs
-- ------------------------------------------------------------------------------
CREATE TABLE video_job (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    series_id UUID REFERENCES series(id) ON DELETE SET NULL,
    topic VARCHAR(500) NOT NULL,
    languages TEXT[] NOT NULL,
    duration_sec INT NOT NULL,
    style_id UUID REFERENCES style_preset(id) ON DELETE SET NULL,
    status VARCHAR(50) NOT NULL,
    current_stage VARCHAR(50) NOT NULL,
    publish_mode VARCHAR(50) NOT NULL, -- REQUIRE_APPROVAL, PUBLIC_NOW, SCHEDULED, PRIVATE
    requested_formats TEXT[] NOT NULL,
    budget_limit_usd NUMERIC(10, 4) NOT NULL DEFAULT 5.0000,
    cost_usd NUMERIC(10, 4) NOT NULL DEFAULT 0.0000,
    error_code VARCHAR(100),
    error_message TEXT,
    created_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
    approved_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
    approved_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------------------------
-- 6. Job Stage Runs (Stage Execution History & Auditing)
-- ------------------------------------------------------------------------------
CREATE TABLE job_stage_run (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id UUID NOT NULL REFERENCES video_job(id) ON DELETE CASCADE,
    stage VARCHAR(50) NOT NULL,
    attempt INT NOT NULL DEFAULT 1,
    status VARCHAR(50) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at TIMESTAMPTZ,
    provider VARCHAR(100),
    provider_task_id VARCHAR(255),
    cost_usd NUMERIC(10, 4) NOT NULL DEFAULT 0.0000,
    input_hash VARCHAR(64) NOT NULL,
    output_ref TEXT,
    error_code VARCHAR(100),
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------------------------
-- 7. Scripts
-- ------------------------------------------------------------------------------
CREATE TABLE script (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id UUID NOT NULL REFERENCES video_job(id) ON DELETE CASCADE,
    language VARCHAR(10) NOT NULL,
    json_payload JSONB NOT NULL,
    schema_version VARCHAR(20) NOT NULL DEFAULT '1.0',
    validated BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------------------------
-- 8. Assets
-- ------------------------------------------------------------------------------
CREATE TABLE asset (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id UUID REFERENCES video_job(id) ON DELETE CASCADE,
    type VARCHAR(50) NOT NULL, -- CHARACTER_SHEET, SCENE_IMAGE, SCENE_CLIP, MUSIC, VOCALS, SUBTITLE, THUMBNAIL, RENDER, PREVIEW
    scene_index INT,
    format VARCHAR(30), -- LANDSCAPE_16_9, SHORTS_9_16, SQUARE_1_1
    language VARCHAR(10),
    s3_key VARCHAR(1024) NOT NULL,
    mime VARCHAR(100) NOT NULL,
    size_bytes BIGINT NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    width INT,
    height INT,
    duration_ms BIGINT,
    provider VARCHAR(100),
    metadata_json JSONB NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- Link character reference asset FK
ALTER TABLE character
    ADD CONSTRAINT fk_character_reference_asset
    FOREIGN KEY (reference_asset_id) REFERENCES asset(id) ON DELETE SET NULL;

-- ------------------------------------------------------------------------------
-- 9. YouTube Connected Accounts
-- ------------------------------------------------------------------------------
CREATE TABLE youtube_account (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    google_subject VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    display_name VARCHAR(255) NOT NULL,
    connected_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
    token_status VARCHAR(50) NOT NULL DEFAULT 'VALID', -- VALID, NEEDS_RECONNECT, REVOKED
    scopes TEXT[] NOT NULL,
    gcp_project_id VARCHAR(100) NOT NULL DEFAULT 'default-gcp-project',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_youtube_account_subject UNIQUE (google_subject)
);

-- ------------------------------------------------------------------------------
-- 10. OAuth Token Vault (AES-256-GCM encrypted tokens)
-- ------------------------------------------------------------------------------
CREATE TABLE oauth_token (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    youtube_account_id UUID NOT NULL REFERENCES youtube_account(id) ON DELETE CASCADE,
    encrypted_refresh_token TEXT NOT NULL,
    iv VARCHAR(64) NOT NULL,
    key_id VARCHAR(100) NOT NULL,
    access_token_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_oauth_token_account UNIQUE (youtube_account_id)
);

-- ------------------------------------------------------------------------------
-- 11. YouTube Channels
-- ------------------------------------------------------------------------------
CREATE TABLE youtube_channel (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    youtube_account_id UUID NOT NULL REFERENCES youtube_account(id) ON DELETE CASCADE,
    channel_id VARCHAR(100) NOT NULL,
    title VARCHAR(255) NOT NULL,
    handle VARCHAR(100),
    default_language VARCHAR(10) NOT NULL DEFAULT 'uz',
    default_privacy VARCHAR(30) NOT NULL DEFAULT 'private',
    made_for_kids_default BOOLEAN NOT NULL DEFAULT TRUE,
    category_id VARCHAR(20) NOT NULL DEFAULT '1', -- 1: Film & Animation
    timezone VARCHAR(50) NOT NULL DEFAULT 'Asia/Tashkent',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    verified_for_custom_thumbnails BOOLEAN NOT NULL DEFAULT FALSE,
    tags_default TEXT[] NOT NULL DEFAULT '{}',
    description_footer TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_youtube_channel_channel_id UNIQUE (channel_id)
);

-- ------------------------------------------------------------------------------
-- 12. Distribution Targets
-- ------------------------------------------------------------------------------
CREATE TABLE distribution_target (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id UUID NOT NULL REFERENCES video_job(id) ON DELETE CASCADE,
    channel_id UUID NOT NULL REFERENCES youtube_channel(id) ON DELETE CASCADE,
    format VARCHAR(30) NOT NULL, -- LANDSCAPE_16_9, SHORTS_9_16, SQUARE_1_1
    language VARCHAR(10) NOT NULL,
    title VARCHAR(100) NOT NULL,
    description VARCHAR(5000) NOT NULL,
    tags TEXT[] NOT NULL DEFAULT '{}',
    category_id VARCHAR(20) NOT NULL DEFAULT '1',
    privacy_status VARCHAR(30) NOT NULL DEFAULT 'private',
    publish_at TIMESTAMPTZ,
    made_for_kids BOOLEAN NOT NULL DEFAULT TRUE,
    contains_synthetic_media BOOLEAN NOT NULL DEFAULT TRUE,
    playlist_ids TEXT[] NOT NULL DEFAULT '{}',
    status VARCHAR(50) NOT NULL DEFAULT 'PLANNED',
    youtube_video_id VARCHAR(100),
    upload_session_uri TEXT,
    bytes_uploaded BIGINT NOT NULL DEFAULT 0,
    attempt INT NOT NULL DEFAULT 0,
    last_error TEXT,
    idempotency_key VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_target_job_channel_format_lang UNIQUE (job_id, channel_id, format, language),
    CONSTRAINT uk_target_idempotency_key UNIQUE (idempotency_key)
);

-- ------------------------------------------------------------------------------
-- 13. Playlists
-- ------------------------------------------------------------------------------
CREATE TABLE playlist (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    channel_id UUID NOT NULL REFERENCES youtube_channel(id) ON DELETE CASCADE,
    youtube_playlist_id VARCHAR(100) NOT NULL,
    title VARCHAR(255) NOT NULL,
    series_id UUID REFERENCES series(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_playlist_channel_yt_id UNIQUE (channel_id, youtube_playlist_id)
);

-- ------------------------------------------------------------------------------
-- 14. Publish Slots (Content Calendar)
-- ------------------------------------------------------------------------------
CREATE TABLE publish_slot (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    channel_id UUID NOT NULL REFERENCES youtube_channel(id) ON DELETE CASCADE,
    cron_expression VARCHAR(100) NOT NULL,
    timezone VARCHAR(50) NOT NULL DEFAULT 'Asia/Tashkent',
    format VARCHAR(30) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------------------------
-- 15. Quota Usage (Pacific Midnight Tracking)
-- ------------------------------------------------------------------------------
CREATE TABLE quota_usage (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gcp_project_id VARCHAR(100) NOT NULL,
    usage_date_pt DATE NOT NULL,
    units_used INT NOT NULL DEFAULT 0,
    units_limit INT NOT NULL DEFAULT 10000,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_quota_project_date UNIQUE (gcp_project_id, usage_date_pt)
);

-- ------------------------------------------------------------------------------
-- 16. API Cost Ledger
-- ------------------------------------------------------------------------------
CREATE TABLE api_cost_ledger (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id UUID REFERENCES video_job(id) ON DELETE SET NULL,
    provider VARCHAR(100) NOT NULL,
    operation VARCHAR(100) NOT NULL,
    units INT NOT NULL DEFAULT 1,
    cost_usd NUMERIC(10, 4) NOT NULL DEFAULT 0.0000,
    at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------------------------
-- 17. Comment Cache
-- ------------------------------------------------------------------------------
CREATE TABLE comment_cache (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    channel_id UUID NOT NULL REFERENCES youtube_channel(id) ON DELETE CASCADE,
    youtube_comment_id VARCHAR(100) NOT NULL,
    video_id VARCHAR(100) NOT NULL,
    author VARCHAR(255) NOT NULL,
    text TEXT NOT NULL,
    moderation_status VARCHAR(50) NOT NULL DEFAULT 'HELD_FOR_REVIEW',
    fetched_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_comment_cache_yt_id UNIQUE (youtube_comment_id)
);

-- ------------------------------------------------------------------------------
-- 18. Analytics Snapshot
-- ------------------------------------------------------------------------------
CREATE TABLE analytics_snapshot (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    channel_id UUID NOT NULL REFERENCES youtube_channel(id) ON DELETE CASCADE,
    youtube_video_id VARCHAR(100) NOT NULL,
    date DATE NOT NULL,
    views BIGINT NOT NULL DEFAULT 0,
    watch_time_minutes NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    avg_view_duration_sec INT NOT NULL DEFAULT 0,
    subscribers_gained INT NOT NULL DEFAULT 0,
    likes INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_analytics_channel_video_date UNIQUE (channel_id, youtube_video_id, date)
);

-- ------------------------------------------------------------------------------
-- 19. Audit Log (Append-only)
-- ------------------------------------------------------------------------------
CREATE TABLE audit_log (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id UUID REFERENCES app_user(id) ON DELETE SET NULL,
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100) NOT NULL,
    entity_id VARCHAR(100) NOT NULL,
    before_json JSONB,
    after_json JSONB,
    ip VARCHAR(45),
    at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- ------------------------------------------------------------------------------
-- 20. Notifications
-- ------------------------------------------------------------------------------
CREATE TABLE notification (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    type VARCHAR(50) NOT NULL,
    payload_json JSONB NOT NULL DEFAULT '{}',
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------------------------
-- 21. Transactional Outbox
-- ------------------------------------------------------------------------------
CREATE TABLE outbox_message (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id VARCHAR(100) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING', -- PENDING, SENT, FAILED
    attempts INT NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sent_at TIMESTAMPTZ
);

-- ------------------------------------------------------------------------------
-- 22. ShedLock (Distributed Scheduled Task Lock Table)
-- ------------------------------------------------------------------------------
CREATE TABLE shedlock (
    name VARCHAR(64) NOT NULL,
    lock_until TIMESTAMPTZ NOT NULL,
    locked_at TIMESTAMPTZ NOT NULL,
    locked_by VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);
