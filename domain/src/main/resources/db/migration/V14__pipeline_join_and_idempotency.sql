-- ==============================================================================
-- KidsToon Studio — Flyway Migration V14: Stage 4 Pipeline Join & Idempotency
-- ==============================================================================

ALTER TABLE video_job
    ADD COLUMN IF NOT EXISTS characters_completed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS music_completed BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX IF NOT EXISTS uk_asset_active_slot
    ON asset (
        job_id,
        type,
        COALESCE(format, 'NONE'),
        COALESCE(language, ''),
        COALESCE(scene_index, -1),
        COALESCE(input_hash, '')
    )
    WHERE job_id IS NOT NULL AND deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_job_stage_run_idempotency
    ON job_stage_run (job_id, stage, input_hash, status);
