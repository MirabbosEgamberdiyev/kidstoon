-- ==============================================================================
-- KidsToon Studio — Flyway Migration V12: Stage 1 Security & Auth Hardening
-- ==============================================================================

-- 1. Disable seeded default staff accounts from V11
UPDATE staff_user
SET status = 'DISABLED',
    mfa_enabled = TRUE
WHERE email IN ('staff@kidstoon.uz', 'admin@kidstoon.uz');

-- 2. Expand MFA secrets to TEXT (AES-256-GCM envelopes) & add server-side pending MFA + replay tracking
ALTER TABLE user_account ALTER COLUMN mfa_secret TYPE TEXT;
ALTER TABLE user_account ADD COLUMN IF NOT EXISTS pending_mfa_secret TEXT;
ALTER TABLE user_account ADD COLUMN IF NOT EXISTS pending_recovery_codes TEXT[] NOT NULL DEFAULT '{}';
ALTER TABLE user_account ADD COLUMN IF NOT EXISTS mfa_last_used_step BIGINT;

ALTER TABLE staff_user ALTER COLUMN mfa_secret TYPE TEXT;
ALTER TABLE staff_user ADD COLUMN IF NOT EXISTS pending_mfa_secret TEXT;
ALTER TABLE staff_user ADD COLUMN IF NOT EXISTS mfa_last_used_step BIGINT;
ALTER TABLE staff_user ADD COLUMN IF NOT EXISTS must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE staff_user ADD COLUMN IF NOT EXISTS failed_login_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE staff_user ADD COLUMN IF NOT EXISTS locked_until TIMESTAMPTZ;

-- 3. Persistent MFA challenge attempt cap (5 attempts per ticket jti)
CREATE TABLE IF NOT EXISTS mfa_ticket_attempt (
    jti VARCHAR(64) PRIMARY KEY,
    subject_id UUID NOT NULL,
    realm VARCHAR(16) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_mfa_ticket_attempt_expires ON mfa_ticket_attempt (expires_at);

-- 4. Dedicated staff refresh tokens with 8-hour absolute session expiry
CREATE TABLE IF NOT EXISTS staff_refresh_token (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    staff_id UUID NOT NULL REFERENCES staff_user(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    jti VARCHAR(64) NOT NULL UNIQUE,
    session_expires_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    revoked_at TIMESTAMPTZ,
    replaced_by_token_hash VARCHAR(64),
    ip VARCHAR(64),
    user_agent TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_staff_refresh_token_staff ON staff_refresh_token (staff_id, revoked);
