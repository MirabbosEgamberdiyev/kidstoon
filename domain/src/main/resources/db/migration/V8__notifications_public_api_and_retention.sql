-- ===================================================================
-- V8: Multi-Channel Notifications, Public API Keys, Webhooks, and Storage Retention
-- ===================================================================

-- 1. Alter User Account for Telegram Pairing
ALTER TABLE user_account
    ADD COLUMN IF NOT EXISTS telegram_chat_id BIGINT,
    ADD COLUMN IF NOT EXISTS telegram_username VARCHAR(100);

CREATE INDEX IF NOT EXISTS idx_user_account_telegram ON user_account (telegram_chat_id) WHERE telegram_chat_id IS NOT NULL;

-- 2. Alter Tenant for Daily YouTube Quota Limit
ALTER TABLE tenant
    ADD COLUMN IF NOT EXISTS daily_youtube_uploads_limit INT NOT NULL DEFAULT 10;

-- 3. Alter Asset for Storage Retention & Lifecycle Cleanup
ALTER TABLE asset
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS expires_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_asset_retention ON asset (tenant_id, type, expires_at) WHERE deleted_at IS NULL;

-- 4. In-App Notifications
ALTER TABLE notification
    ADD COLUMN IF NOT EXISTS title VARCHAR(255),
    ADD COLUMN IF NOT EXISTS message TEXT,
    ADD COLUMN IF NOT EXISTS is_read BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS metadata_json JSONB NOT NULL DEFAULT '{}'::jsonb;

ALTER TABLE notification ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS notification_tenant_isolation ON notification;
CREATE POLICY notification_tenant_isolation ON notification
    USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE INDEX IF NOT EXISTS idx_notification_tenant_user_read ON notification (tenant_id, user_id, is_read, created_at DESC);

-- 5. User Notification Preferences
CREATE TABLE IF NOT EXISTS notification_preference (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
    channel VARCHAR(32) NOT NULL, -- IN_APP, EMAIL, TELEGRAM
    event_type VARCHAR(64) NOT NULL, -- JOB_COMPLETED, JOB_FAILED, APPROVAL_NEEDED, LOW_CREDITS, CHANNEL_RECONNECT, SECURITY_ALERT
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_notification_preference UNIQUE (user_id, channel, event_type)
);

ALTER TABLE notification_preference ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS notification_preference_tenant_isolation ON notification_preference;
CREATE POLICY notification_preference_tenant_isolation ON notification_preference
    USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE INDEX IF NOT EXISTS idx_notification_pref_user ON notification_preference (user_id, channel);

-- 6. Telegram Deep-Link Pairing Tokens
CREATE TABLE IF NOT EXISTS telegram_link_token (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
    token VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_telegram_link_token ON telegram_link_token (token, expires_at);

-- 7. Public API Keys (Personal / Tenant API Keys)
CREATE TABLE IF NOT EXISTS api_key (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    key_prefix VARCHAR(16) NOT NULL,
    key_hash VARCHAR(64) NOT NULL UNIQUE,
    scopes VARCHAR(255) NOT NULL DEFAULT 'jobs:read,jobs:write',
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMPTZ,
    last_used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE api_key ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS api_key_tenant_isolation ON api_key;
CREATE POLICY api_key_tenant_isolation ON api_key
    USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE INDEX IF NOT EXISTS idx_api_key_hash ON api_key (key_hash) WHERE revoked = FALSE;
CREATE INDEX IF NOT EXISTS idx_api_key_tenant ON api_key (tenant_id, created_at DESC);

-- 8. Outbound Webhook Subscriptions
CREATE TABLE IF NOT EXISTS webhook_subscription (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    url VARCHAR(1024) NOT NULL,
    secret VARCHAR(64) NOT NULL,
    events VARCHAR(255) NOT NULL, -- e.g. job.completed,video.published
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE webhook_subscription ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS webhook_subscription_tenant_isolation ON webhook_subscription;
CREATE POLICY webhook_subscription_tenant_isolation ON webhook_subscription
    USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE INDEX IF NOT EXISTS idx_webhook_sub_tenant ON webhook_subscription (tenant_id, active);

-- 9. Outbound Webhook Delivery Attempts
CREATE TABLE IF NOT EXISTS webhook_delivery_attempt (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    subscription_id UUID NOT NULL REFERENCES webhook_subscription(id) ON DELETE CASCADE,
    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    status_code INT,
    attempt_number INT NOT NULL DEFAULT 1,
    response_body TEXT,
    success BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE webhook_delivery_attempt ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS webhook_delivery_attempt_tenant_isolation ON webhook_delivery_attempt;
CREATE POLICY webhook_delivery_attempt_tenant_isolation ON webhook_delivery_attempt
    USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE INDEX IF NOT EXISTS idx_webhook_delivery_sub ON webhook_delivery_attempt (subscription_id, created_at DESC);
