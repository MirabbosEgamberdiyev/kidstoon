-- ==============================================================================
-- Flyway Migration V3: Rename character table to cartoon_character
-- ==============================================================================

-- 1. Rename table character to cartoon_character
ALTER TABLE character RENAME TO cartoon_character;

-- 2. Rename reference asset foreign key constraint
ALTER TABLE cartoon_character RENAME CONSTRAINT fk_character_reference_asset TO fk_cartoon_character_reference_asset;

-- 3. Create index on series_id for cartoon_character queries
CREATE INDEX IF NOT EXISTS idx_cartoon_character_series_id ON cartoon_character(series_id);
