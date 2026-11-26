-- ==============================================================================
-- V15: Rebind user reference FKs from legacy app_user to user_account
-- ==============================================================================

UPDATE video_job
SET created_by = NULL
WHERE created_by IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM user_account ua WHERE ua.id = video_job.created_by);

UPDATE video_job
SET approved_by = NULL
WHERE approved_by IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM user_account ua WHERE ua.id = video_job.approved_by);

ALTER TABLE video_job DROP CONSTRAINT IF EXISTS video_job_created_by_fkey;
ALTER TABLE video_job
    ADD CONSTRAINT video_job_created_by_fkey
    FOREIGN KEY (created_by) REFERENCES user_account(id) ON DELETE SET NULL;

ALTER TABLE video_job DROP CONSTRAINT IF EXISTS video_job_approved_by_fkey;
ALTER TABLE video_job
    ADD CONSTRAINT video_job_approved_by_fkey
    FOREIGN KEY (approved_by) REFERENCES user_account(id) ON DELETE SET NULL;

UPDATE youtube_account
SET connected_by = NULL
WHERE connected_by IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM user_account ua WHERE ua.id = youtube_account.connected_by);

ALTER TABLE youtube_account DROP CONSTRAINT IF EXISTS youtube_account_connected_by_fkey;
ALTER TABLE youtube_account
    ADD CONSTRAINT youtube_account_connected_by_fkey
    FOREIGN KEY (connected_by) REFERENCES user_account(id) ON DELETE SET NULL;

UPDATE content_moderation_log
SET user_id = NULL
WHERE user_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM user_account ua WHERE ua.id = content_moderation_log.user_id);

ALTER TABLE content_moderation_log DROP CONSTRAINT IF EXISTS content_moderation_log_user_id_fkey;
ALTER TABLE content_moderation_log
    ADD CONSTRAINT content_moderation_log_user_id_fkey
    FOREIGN KEY (user_id) REFERENCES user_account(id) ON DELETE SET NULL;
