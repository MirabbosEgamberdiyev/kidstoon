-- ==============================================================================
-- KidsToon Studio — Flyway Migration V16: Password reset & email verification tokens
-- Only the SHA-256 hash of each 256-bit random token is stored; tokens are single-use (used_at).
-- ==============================================================================
CREATE TABLE IF NOT EXISTS user_auth_token (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
    purpose VARCHAR(32) NOT NULL CHECK (purpose IN ('PASSWORD_RESET', 'EMAIL_VERIFICATION')),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_user_auth_token_user_purpose ON user_auth_token (user_id, purpose);
CREATE INDEX IF NOT EXISTS idx_user_auth_token_expires ON user_auth_token (expires_at);
