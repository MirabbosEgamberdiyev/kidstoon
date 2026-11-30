-- ==============================================================================
-- KidsToon Studio — Flyway Migration V18: Repair schema drift on youtube_account.scopes
-- Some development databases had scopes as JSONB while the entity (Hibernate
-- ddl-auto: validate) expects TEXT[]. Convert only when drifted; no-op on fresh databases.
-- (ALTER ... USING cannot contain a subquery, hence add / copy / drop / rename.)
-- ==============================================================================
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
          FROM information_schema.columns
         WHERE table_schema = current_schema()
           AND table_name = 'youtube_account'
           AND column_name = 'scopes'
           AND udt_name = 'jsonb'
    ) THEN
        ALTER TABLE youtube_account ADD COLUMN scopes_text TEXT[] NOT NULL DEFAULT '{}';
        UPDATE youtube_account
           SET scopes_text = ARRAY(
               SELECT jsonb_array_elements_text(
                   CASE WHEN jsonb_typeof(scopes) = 'array' THEN scopes ELSE '[]'::jsonb END));
        ALTER TABLE youtube_account DROP COLUMN scopes;
        ALTER TABLE youtube_account RENAME COLUMN scopes_text TO scopes;
        ALTER TABLE youtube_account ALTER COLUMN scopes DROP DEFAULT;
    END IF;
END
$$;
