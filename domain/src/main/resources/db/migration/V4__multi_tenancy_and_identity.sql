-- ==============================================================================
-- KidsToon Studio — Flyway Migration V4: Multi-Tenancy and Identity
-- PostgreSQL 16
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- 1. Tenants Table
-- ------------------------------------------------------------------------------
CREATE TABLE tenant (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(200) NOT NULL,
    type VARCHAR(32) NOT NULL DEFAULT 'PERSONAL', -- PERSONAL, TEAM
    plan_id VARCHAR(64) NOT NULL DEFAULT 'free',
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE', -- ACTIVE, SUSPENDED, DELETED
    country VARCHAR(10) NOT NULL DEFAULT 'UZ',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- Seed Default System / Initial Tenant
INSERT INTO tenant (id, name, type, plan_id, status, country)
VALUES ('00000000-0000-0000-0000-000000000001', 'KidsToon Studio Default', 'TEAM', 'enterprise', 'ACTIVE', 'UZ')
ON CONFLICT (id) DO NOTHING;

-- ------------------------------------------------------------------------------
-- 2. User Accounts Table (Replaces/Extends app_user)
-- ------------------------------------------------------------------------------
CREATE TABLE user_account (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL,
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    phone VARCHAR(50),
    locale VARCHAR(10) NOT NULL DEFAULT 'uz',
    timezone VARCHAR(50) NOT NULL DEFAULT 'Asia/Tashkent',
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE', -- ACTIVE, SUSPENDED, DELETED, PENDING_VERIFICATION
    last_login_at TIMESTAMPTZ,
    mfa_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    mfa_secret VARCHAR(64),
    recovery_codes TEXT[] NOT NULL DEFAULT '{}',
    marketing_consent BOOLEAN NOT NULL DEFAULT FALSE,
    terms_accepted_version VARCHAR(20) NOT NULL DEFAULT '1.0',
    terms_accepted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    age_confirmed_18_plus BOOLEAN NOT NULL DEFAULT TRUE,
    failed_login_attempts INT NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_user_account_email UNIQUE (email)
);

-- Backfill from existing app_user if present
INSERT INTO user_account (id, email, email_verified, password_hash, display_name, locale, status, created_at, updated_at, version)
SELECT id, email, TRUE, password_hash, display_name, locale,
       CASE WHEN active THEN 'ACTIVE' ELSE 'SUSPENDED' END,
       created_at, updated_at, version
FROM app_user
ON CONFLICT (id) DO NOTHING;

-- ------------------------------------------------------------------------------
-- 3. Tenant Memberships Table
-- ------------------------------------------------------------------------------
CREATE TABLE membership (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
    role VARCHAR(32) NOT NULL DEFAULT 'VIEWER', -- OWNER, ADMIN, EDITOR, VIEWER
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_membership_tenant_user UNIQUE (tenant_id, user_id)
);

-- Backfill membership for migrated users
INSERT INTO membership (tenant_id, user_id, role)
SELECT '00000000-0000-0000-0000-000000000001', id, 'OWNER'
FROM user_account
ON CONFLICT (tenant_id, user_id) DO NOTHING;

-- ------------------------------------------------------------------------------
-- 4. Tenant Invitations Table
-- ------------------------------------------------------------------------------
CREATE TABLE invitation (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    email VARCHAR(255) NOT NULL,
    role VARCHAR(32) NOT NULL DEFAULT 'EDITOR',
    token_hash VARCHAR(64) NOT NULL,
    invited_by UUID REFERENCES user_account(id) ON DELETE SET NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    accepted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_invitation_tenant_email UNIQUE (tenant_id, email)
);

-- ------------------------------------------------------------------------------
-- 5. Staff Users Table (Admin-UI Operator Realm)
-- ------------------------------------------------------------------------------
CREATE TABLE staff_user (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    role VARCHAR(32) NOT NULL, -- SUPERADMIN, SUPPORT, MODERATOR, FINANCE
    mfa_secret VARCHAR(64),
    mfa_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE', -- ACTIVE, SUSPENDED
    last_login_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_staff_user_email UNIQUE (email)
);

-- ------------------------------------------------------------------------------
-- 6. Staff Audit Log Table
-- ------------------------------------------------------------------------------
CREATE TABLE staff_audit_log (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    staff_user_id UUID NOT NULL REFERENCES staff_user(id) ON DELETE CASCADE,
    action VARCHAR(100) NOT NULL,
    target_tenant_id UUID REFERENCES tenant(id) ON DELETE SET NULL,
    reason TEXT NOT NULL,
    details JSONB NOT NULL DEFAULT '{}',
    ip VARCHAR(45),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- ------------------------------------------------------------------------------
-- 7. Refresh Tokens Table (Rotating session storage with reuse detection)
-- ------------------------------------------------------------------------------
CREATE TABLE refresh_token (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL,
    jti VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    revoked_at TIMESTAMPTZ,
    replaced_by_token_hash VARCHAR(64),
    ip VARCHAR(45),
    user_agent TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_refresh_token_hash UNIQUE (token_hash),
    CONSTRAINT uk_refresh_token_jti UNIQUE (jti)
);

-- ------------------------------------------------------------------------------
-- 8. Add tenant_id NOT NULL and FKs to all Tenant-Owned Tables
-- ------------------------------------------------------------------------------

-- Video Job
ALTER TABLE video_job ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE video_job SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE video_job ALTER COLUMN tenant_id SET NOT NULL;

-- Series
ALTER TABLE series ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE series SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE series ALTER COLUMN tenant_id SET NOT NULL;

-- Style Preset (Nullable for system presets; non-null for tenant-created presets)
ALTER TABLE style_preset ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;

-- Cartoon Character
ALTER TABLE cartoon_character ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE cartoon_character SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE cartoon_character ALTER COLUMN tenant_id SET NOT NULL;

-- Asset
ALTER TABLE asset ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE asset SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE asset ALTER COLUMN tenant_id SET NOT NULL;

-- YouTube Account
ALTER TABLE youtube_account ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE youtube_account SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE youtube_account ALTER COLUMN tenant_id SET NOT NULL;

-- YouTube Channel
ALTER TABLE youtube_channel ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE youtube_channel SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE youtube_channel ALTER COLUMN tenant_id SET NOT NULL;

-- Distribution Target
ALTER TABLE distribution_target ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE distribution_target SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE distribution_target ALTER COLUMN tenant_id SET NOT NULL;

-- Playlist
ALTER TABLE playlist ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE playlist SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE playlist ALTER COLUMN tenant_id SET NOT NULL;

-- Publish Slot
ALTER TABLE publish_slot ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE publish_slot SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE publish_slot ALTER COLUMN tenant_id SET NOT NULL;

-- Comment Cache
ALTER TABLE comment_cache ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE comment_cache SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE comment_cache ALTER COLUMN tenant_id SET NOT NULL;

-- Analytics Snapshot
ALTER TABLE analytics_snapshot ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE analytics_snapshot SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE analytics_snapshot ALTER COLUMN tenant_id SET NOT NULL;

-- Notification
ALTER TABLE notification ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE notification SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE notification ALTER COLUMN tenant_id SET NOT NULL;

-- Audit Log
ALTER TABLE audit_log ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE audit_log SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE audit_log ALTER COLUMN tenant_id SET NOT NULL;

-- API Cost Ledger
ALTER TABLE api_cost_ledger ADD COLUMN tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE;
UPDATE api_cost_ledger SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE api_cost_ledger ALTER COLUMN tenant_id SET NOT NULL;

-- ------------------------------------------------------------------------------
-- 9. High-Performance Composite Indexes Starting with tenant_id
-- ------------------------------------------------------------------------------
CREATE INDEX idx_video_job_tenant_created ON video_job (tenant_id, created_at DESC);
CREATE INDEX idx_series_tenant_created ON series (tenant_id, created_at DESC);
CREATE INDEX idx_cartoon_character_tenant_series ON cartoon_character (tenant_id, series_id);
CREATE INDEX idx_style_preset_tenant ON style_preset (tenant_id);
CREATE INDEX idx_asset_tenant_type ON asset (tenant_id, type);
CREATE INDEX idx_youtube_account_tenant ON youtube_account (tenant_id);
CREATE INDEX idx_youtube_channel_tenant ON youtube_channel (tenant_id);
CREATE INDEX idx_distribution_target_tenant_status ON distribution_target (tenant_id, status);
CREATE INDEX idx_playlist_tenant ON playlist (tenant_id);
CREATE INDEX idx_publish_slot_tenant ON publish_slot (tenant_id);
CREATE INDEX idx_comment_cache_tenant ON comment_cache (tenant_id);
CREATE INDEX idx_analytics_snapshot_tenant ON analytics_snapshot (tenant_id);
CREATE INDEX idx_notification_tenant_user ON notification (tenant_id, user_id, read_at);
CREATE INDEX idx_audit_log_tenant_at ON audit_log (tenant_id, at DESC);
CREATE INDEX idx_api_cost_ledger_tenant_at ON api_cost_ledger (tenant_id, at DESC);
CREATE INDEX idx_membership_user ON membership (user_id);
CREATE INDEX idx_refresh_token_user_tenant ON refresh_token (user_id, tenant_id);

-- ------------------------------------------------------------------------------
-- 10. Database Row-Level Security (RLS) Isolation Policies
-- ------------------------------------------------------------------------------
ALTER TABLE video_job ENABLE ROW LEVEL SECURITY;
CREATE POLICY video_job_tenant_isolation ON video_job
    FOR ALL
    USING (
        current_setting('app.current_tenant_id', true) IS NULL
        OR current_setting('app.current_tenant_id', true) = ''
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

ALTER TABLE series ENABLE ROW LEVEL SECURITY;
CREATE POLICY series_tenant_isolation ON series
    FOR ALL
    USING (
        current_setting('app.current_tenant_id', true) IS NULL
        OR current_setting('app.current_tenant_id', true) = ''
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

ALTER TABLE cartoon_character ENABLE ROW LEVEL SECURITY;
CREATE POLICY cartoon_character_tenant_isolation ON cartoon_character
    FOR ALL
    USING (
        current_setting('app.current_tenant_id', true) IS NULL
        OR current_setting('app.current_tenant_id', true) = ''
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

ALTER TABLE asset ENABLE ROW LEVEL SECURITY;
CREATE POLICY asset_tenant_isolation ON asset
    FOR ALL
    USING (
        current_setting('app.current_tenant_id', true) IS NULL
        OR current_setting('app.current_tenant_id', true) = ''
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

ALTER TABLE distribution_target ENABLE ROW LEVEL SECURITY;
CREATE POLICY distribution_target_tenant_isolation ON distribution_target
    FOR ALL
    USING (
        current_setting('app.current_tenant_id', true) IS NULL
        OR current_setting('app.current_tenant_id', true) = ''
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
