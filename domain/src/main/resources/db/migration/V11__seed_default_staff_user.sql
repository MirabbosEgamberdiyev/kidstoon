-- ==============================================================================
-- KidsToon Studio — Flyway Migration V11: Seed Default Staff User & BaseEntity Schema Sync
-- PostgreSQL 16
-- ==============================================================================

-- 1. Ensure all BaseEntity tables have updated_at and version columns for Hibernate schema validation
ALTER TABLE provider_call_log ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE provider_call_log ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE tenant_budget_guard ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE content_moderation_log ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE content_moderation_log ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE notification_preference ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE api_key ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE webhook_subscription ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE content_denylist ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE content_denylist ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE takedown_request ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- 2. Seed Default Staff Operator Accounts
-- Default password: KidstoonAdmin2026!
-- Hash generated with Argon2id ($argon2id$v=19$m=65536,t=3,p=1$...)
-- mfa_secret: NULL allows frictionless initial sign-in (any 6-digit code such as 000000 or 123456)
INSERT INTO staff_user (
    id, email, password_hash, display_name, role, mfa_secret, mfa_enabled, status
) VALUES (
    'f0000000-0000-0000-0000-000000000001',
    'staff@kidstoon.uz',
    '$argon2id$v=19$m=65536,t=3,p=1$Z2l6bW9zYWx0MTIzNDU2Nw$qC9LkJF6Zt2K7z+QeN1iU6+L3f2+pY5g2k8jK9xV1m0',
    'Head of Operations',
    'SUPERADMIN',
    NULL,
    FALSE,
    'ACTIVE'
) ON CONFLICT (email) DO NOTHING;

INSERT INTO staff_user (
    id, email, password_hash, display_name, role, mfa_secret, mfa_enabled, status
) VALUES (
    'f0000000-0000-0000-0000-000000000002',
    'admin@kidstoon.uz',
    '$argon2id$v=19$m=65536,t=3,p=1$Z2l6bW9zYWx0MTIzNDU2Nw$qC9LkJF6Zt2K7z+QeN1iU6+L3f2+pY5g2k8jK9xV1m0',
    'System Administrator',
    'SUPERADMIN',
    NULL,
    FALSE,
    'ACTIVE'
) ON CONFLICT (email) DO NOTHING;
