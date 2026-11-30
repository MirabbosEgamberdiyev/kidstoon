-- ==============================================================================
-- KidsToon Studio — Flyway Migration V17: RLS for remaining tenant tables and
-- tenant audit_log immutability
-- ==============================================================================
-- Gaps closed:
--   1. audit_log, playlist, refresh_token, takedown_request carried tenant_id but had no RLS.
--   2. audit_log (tenant) had no append-only trigger (staff_audit_log / credit_ledger do, see V9).
--
-- Policy model (identical semantics to V13 tenant_isolation_policy):
--   * No tenant GUC set (login/refresh before tenant context, public takedown submission,
--     schedulers, system writers)  -> allowed (these flows cannot know a tenant yet).
--   * app.is_staff = 'true' (platform staff without target tenant)       -> allowed.
--   * Otherwise only rows whose tenant_id = app.current_tenant_id are visible / writable.
-- Isolation is therefore enforced for every request that carries a tenant context under the
-- non-superuser kidstoon_app role (see TenantRlsDataSourceConfig).
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- Helper: current authenticated user (set by TenantRlsDataSourceConfig). Needed so a user's
-- "log out everywhere" / reuse-detection can revoke refresh tokens in ALL of their tenants.
-- ------------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION kidstoon_current_user_id() RETURNS UUID AS $$
DECLARE
    val TEXT := NULLIF(current_setting('app.current_user_id', true), '');
BEGIN
    IF val IS NULL THEN
        RETURN NULL;
    END IF;
    RETURN val::uuid;
EXCEPTION WHEN OTHERS THEN
    RETURN NULL;
END;
$$ LANGUAGE plpgsql STABLE;

-- ------------------------------------------------------------------------------
-- playlist, takedown_request: standard V13 tenant policy
-- (takedown_request.tenant_id is nullable: unattributed public DMCA rows are only visible to
--  no-tenant-context callers and staff, never to a tenant-scoped session.)
-- ------------------------------------------------------------------------------
DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY['playlist', 'takedown_request'] LOOP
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
END $$;

-- ------------------------------------------------------------------------------
-- refresh_token: tenant policy PLUS "own tokens" access by authenticated user id.
-- Token lookups by hash at /auth/refresh happen with no tenant context (allowed above).
-- ------------------------------------------------------------------------------
ALTER TABLE refresh_token ENABLE ROW LEVEL SECURITY;
ALTER TABLE refresh_token FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON refresh_token;
CREATE POLICY tenant_isolation_policy ON refresh_token
    FOR ALL
    USING (
        kidstoon_current_tenant_id() IS NULL
        OR COALESCE(current_setting('app.is_staff', true), '') = 'true'
        OR tenant_id = kidstoon_current_tenant_id()
        OR user_id = kidstoon_current_user_id()
    )
    WITH CHECK (
        kidstoon_current_tenant_id() IS NULL
        OR COALESCE(current_setting('app.is_staff', true), '') = 'true'
        OR tenant_id = kidstoon_current_tenant_id()
        OR user_id = kidstoon_current_user_id()
    );

-- ------------------------------------------------------------------------------
-- audit_log: tenant-isolated reads; INSERT is permissive (append-only sink written by system,
-- staff and async workers whose tenant GUC may differ from the audited tenant).
-- UPDATE/DELETE use the tenant predicate (and are additionally blocked by the trigger below).
-- ------------------------------------------------------------------------------
ALTER TABLE audit_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON audit_log;
DROP POLICY IF EXISTS audit_log_select_policy ON audit_log;
DROP POLICY IF EXISTS audit_log_insert_policy ON audit_log;
DROP POLICY IF EXISTS audit_log_update_policy ON audit_log;
DROP POLICY IF EXISTS audit_log_delete_policy ON audit_log;

CREATE POLICY audit_log_select_policy ON audit_log FOR SELECT USING (
    kidstoon_current_tenant_id() IS NULL
    OR COALESCE(current_setting('app.is_staff', true), '') = 'true'
    OR tenant_id = kidstoon_current_tenant_id()
);
CREATE POLICY audit_log_insert_policy ON audit_log FOR INSERT WITH CHECK (true);
CREATE POLICY audit_log_update_policy ON audit_log FOR UPDATE USING (
    kidstoon_current_tenant_id() IS NULL
    OR COALESCE(current_setting('app.is_staff', true), '') = 'true'
    OR tenant_id = kidstoon_current_tenant_id()
) WITH CHECK (
    kidstoon_current_tenant_id() IS NULL
    OR COALESCE(current_setting('app.is_staff', true), '') = 'true'
    OR tenant_id = kidstoon_current_tenant_id()
);
CREATE POLICY audit_log_delete_policy ON audit_log FOR DELETE USING (
    kidstoon_current_tenant_id() IS NULL
    OR COALESCE(current_setting('app.is_staff', true), '') = 'true'
    OR tenant_id = kidstoon_current_tenant_id()
);

-- ------------------------------------------------------------------------------
-- audit_log immutability.
-- Direct UPDATE/DELETE statements are rejected. The ONLY exceptions are changes performed by
-- FK referential actions (pg_trigger_depth() > 1), which the schema relies on:
--   * tenant deletion      -> ON DELETE CASCADE removes the tenant's audit rows
--   * actor user deletion  -> ON DELETE SET NULL nulls actor_id (only that column may change)
-- GDPR erasure (ComplianceController) anonymizes user_account in place and appends an audit row;
-- it never rewrites audit_log, so no application-level exception is required.
-- ------------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION prevent_tenant_audit_log_modification()
RETURNS TRIGGER AS $$
BEGIN
    IF pg_trigger_depth() > 1 THEN
        IF TG_OP = 'DELETE' THEN
            RETURN OLD;
        END IF;
        IF TG_OP = 'UPDATE'
           AND (to_jsonb(NEW) - 'actor_id') = (to_jsonb(OLD) - 'actor_id') THEN
            RETURN NEW;
        END IF;
    END IF;
    RAISE EXCEPTION 'OWASP ASVS Violation: audit_log is append-only and immutable. UPDATE and DELETE operations are forbidden.';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_audit_log_immutable ON audit_log;
CREATE TRIGGER trg_audit_log_immutable
    BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW
    EXECUTE FUNCTION prevent_tenant_audit_log_modification();
