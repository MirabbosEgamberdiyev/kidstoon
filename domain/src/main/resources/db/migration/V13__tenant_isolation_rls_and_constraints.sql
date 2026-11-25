-- ==============================================================================
-- KidsToon Studio — Flyway Migration V13: Stage 2 Tenant Isolation, RLS & SSE
-- ==============================================================================

-- 1. P1-16: Scope YouTube Google subject uniqueness to (tenant_id, google_subject)
ALTER TABLE youtube_account DROP CONSTRAINT IF EXISTS uk_youtube_account_subject;
ALTER TABLE youtube_account ADD CONSTRAINT uk_youtube_account_tenant_subject UNIQUE (tenant_id, google_subject);

-- 2. Persistent single-use SSE tickets (replaces in-memory ConcurrentHashMap)
CREATE TABLE IF NOT EXISTS sse_ticket (
    ticket VARCHAR(128) PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    job_id UUID NOT NULL REFERENCES video_job(id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_sse_ticket_expires ON sse_ticket (expires_at);
CREATE INDEX IF NOT EXISTS idx_sse_ticket_tenant_job ON sse_ticket (tenant_id, job_id);

-- 3. Non-superuser runtime role (subject to RLS) for verification & production least privilege
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'kidstoon_app') THEN
        CREATE ROLE kidstoon_app NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
    END IF;
END $$;

GRANT USAGE ON SCHEMA public TO kidstoon_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO kidstoon_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO kidstoon_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO kidstoon_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO kidstoon_app;

-- Helper called once per transaction by TenantRlsDataSourceConfig
CREATE OR REPLACE FUNCTION kidstoon_apply_rls_context(p_tenant_id TEXT, p_is_staff TEXT, p_use_app_role BOOLEAN)
RETURNS VOID AS $$
BEGIN
    IF p_use_app_role AND current_user <> 'kidstoon_app' THEN
        BEGIN
            SET LOCAL ROLE kidstoon_app;
        EXCEPTION WHEN insufficient_privilege THEN
            NULL;
        END;
    END IF;
    PERFORM set_config('app.current_tenant_id', COALESCE(p_tenant_id, ''), true);
    PERFORM set_config('app.is_staff', COALESCE(p_is_staff, 'false'), true);
END;
$$ LANGUAGE plpgsql;

-- 4. Defense-in-depth RLS helper (safe when app.current_tenant_id is unset/empty)
CREATE OR REPLACE FUNCTION kidstoon_current_tenant_id() RETURNS UUID AS $$
DECLARE
    val TEXT := NULLIF(current_setting('app.current_tenant_id', true), '');
BEGIN
    IF val IS NULL THEN
        RETURN NULL;
    END IF;
    RETURN val::uuid;
EXCEPTION WHEN OTHERS THEN
    RETURN NULL;
END;
$$ LANGUAGE plpgsql STABLE;

-- Enable & FORCE RLS across all tenant-owned tables
DO $$
DECLARE
    tbl TEXT;
    strict_tables TEXT[] := ARRAY[
        'video_job', 'series', 'cartoon_character', 'asset', 'distribution_target',
        'youtube_account', 'youtube_channel', 'publish_slot', 'analytics_snapshot', 'comment_cache',
        'credit_account', 'credit_ledger', 'subscription', 'promo_redemption',
        'payment_order', 'invoice', 'api_cost_ledger', 'tenant_budget_guard',
        'content_moderation_log', 'notification', 'notification_preference',
        'api_key', 'webhook_subscription', 'webhook_delivery_attempt',
        'membership', 'invitation', 'sse_ticket'
    ];
BEGIN
    FOREACH tbl IN ARRAY strict_tables LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY;', tbl);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY;', tbl);
        EXECUTE format('DROP POLICY IF EXISTS tenant_isolation_policy ON %I;', tbl);
        EXECUTE format(
            'CREATE POLICY tenant_isolation_policy ON %I FOR ALL USING ('
            'kidstoon_current_tenant_id() IS NULL '
            'OR COALESCE(current_setting(''app.is_staff'', true), '''') = ''true'' '
            'OR tenant_id = kidstoon_current_tenant_id()'
            ') WITH CHECK ('
            'kidstoon_current_tenant_id() IS NULL '
            'OR COALESCE(current_setting(''app.is_staff'', true), '''') = ''true'' '
            'OR tenant_id = kidstoon_current_tenant_id()'
            ');',
            tbl
        );
    END LOOP;

    -- style_preset allows system-wide shared presets (tenant_id IS NULL)
    ALTER TABLE style_preset ENABLE ROW LEVEL SECURITY;
    ALTER TABLE style_preset FORCE ROW LEVEL SECURITY;
    DROP POLICY IF EXISTS tenant_isolation_policy ON style_preset;
    CREATE POLICY tenant_isolation_policy ON style_preset
        FOR ALL
        USING (
            tenant_id IS NULL
            OR kidstoon_current_tenant_id() IS NULL
            OR COALESCE(current_setting('app.is_staff', true), '') = 'true'
            OR tenant_id = kidstoon_current_tenant_id()
        )
        WITH CHECK (
            kidstoon_current_tenant_id() IS NULL
            OR COALESCE(current_setting('app.is_staff', true), '') = 'true'
            OR tenant_id = kidstoon_current_tenant_id()
        );
END $$;
