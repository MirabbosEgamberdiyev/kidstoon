-- ===================================================================
-- V7: Pipeline Resilience, Provider Cost Ledger, Budget Guard, and Content Moderation
-- ===================================================================

-- 1. Alter Tenant with Concurrency and Moderation Flags
ALTER TABLE tenant
    ADD COLUMN IF NOT EXISTS moderation_violation_count INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS flagged_for_review BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS concurrency_limit INT NOT NULL DEFAULT 2;

-- 2. Alter VideoJob with Review, Priority and Moderation Explanation
ALTER TABLE video_job
    ADD COLUMN IF NOT EXISTS moderation_reason TEXT,
    ADD COLUMN IF NOT EXISTS script_approved BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS priority INT NOT NULL DEFAULT 5,
    ADD COLUMN IF NOT EXISTS requires_script_review BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_video_job_tenant_priority ON video_job (tenant_id, priority DESC, created_at ASC);

-- 3. Alter Asset with Scene Index and Input Hash for Caching & Regeneration
ALTER TABLE asset
    ADD COLUMN IF NOT EXISTS scene_index INT,
    ADD COLUMN IF NOT EXISTS input_hash VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_asset_job_scene_type ON asset (job_id, scene_index, type);
CREATE INDEX IF NOT EXISTS idx_asset_input_hash ON asset (input_hash);

-- 4. Provider Call Log (Fine-grained per-call Cost and Token Ledger)
CREATE TABLE IF NOT EXISTS provider_call_log (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID REFERENCES tenant(id) ON DELETE CASCADE,
    job_id UUID REFERENCES video_job(id) ON DELETE SET NULL,
    provider_type VARCHAR(64) NOT NULL,
    provider_name VARCHAR(64) NOT NULL,
    operation VARCHAR(128) NOT NULL,
    prompt_tokens INT,
    completion_tokens INT,
    units_count INT,
    duration_ms BIGINT,
    cost_usd NUMERIC(10, 6) NOT NULL DEFAULT 0.000000,
    cost_uzs NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(32) NOT NULL,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_provider_call_log_tenant ON provider_call_log (tenant_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_provider_call_log_job ON provider_call_log (job_id);
CREATE INDEX IF NOT EXISTS idx_provider_call_log_provider ON provider_call_log (provider_name, status);

-- 5. Tenant Budget Guard (Daily & Monthly Spend Guardrails)
CREATE TABLE IF NOT EXISTS tenant_budget_guard (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL UNIQUE REFERENCES tenant(id) ON DELETE CASCADE,
    daily_budget_usd NUMERIC(10, 2) NOT NULL DEFAULT 50.00,
    monthly_budget_usd NUMERIC(10, 2) NOT NULL DEFAULT 500.00,
    current_day_spent_usd NUMERIC(10, 4) NOT NULL DEFAULT 0.00,
    current_month_spent_usd NUMERIC(10, 4) NOT NULL DEFAULT 0.00,
    last_spend_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_tenant_budget_guard_tenant ON tenant_budget_guard (tenant_id);

-- 6. Content Moderation Violation Log
CREATE TABLE IF NOT EXISTS content_moderation_log (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    job_id UUID REFERENCES video_job(id) ON DELETE CASCADE,
    user_id UUID REFERENCES app_user(id) ON DELETE SET NULL,
    source VARCHAR(32) NOT NULL,
    flagged_terms JSONB,
    reason TEXT NOT NULL,
    content_snippet TEXT,
    severity VARCHAR(32) NOT NULL DEFAULT 'HIGH',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_content_moderation_log_tenant ON content_moderation_log (tenant_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_content_moderation_log_job ON content_moderation_log (job_id);

-- 7. Row Level Security Policies
ALTER TABLE provider_call_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_budget_guard ENABLE ROW LEVEL SECURITY;
ALTER TABLE content_moderation_log ENABLE ROW LEVEL SECURITY;

CREATE POLICY provider_call_log_tenant_isolation ON provider_call_log
    USING (
        current_setting('app.is_staff', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.is_staff', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID
    );

CREATE POLICY tenant_budget_guard_tenant_isolation ON tenant_budget_guard
    USING (
        current_setting('app.is_staff', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.is_staff', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID
    );

CREATE POLICY content_moderation_log_tenant_isolation ON content_moderation_log
    USING (
        current_setting('app.is_staff', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.is_staff', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID
    );
