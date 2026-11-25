-- ------------------------------------------------------------------------------
-- V10: Compliance, Copyright Denylist, DMCA Takedowns & Policy Hardening
-- ------------------------------------------------------------------------------

-- 1. Content Trademark and Safety Denylist
CREATE TABLE IF NOT EXISTS content_denylist (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    term VARCHAR(255) NOT NULL UNIQUE,
    category VARCHAR(64) NOT NULL DEFAULT 'TRADEMARK', -- TRADEMARK, COPYRIGHT, CHILD_SAFETY, DECEPTIVE_METADATA
    severity VARCHAR(32) NOT NULL DEFAULT 'BLOCK',     -- BLOCK, WARN
    reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_content_denylist_term ON content_denylist(term);
CREATE INDEX IF NOT EXISTS idx_content_denylist_category ON content_denylist(category);

-- Seed initial high-risk trademarks, commercial cartoon characters, and dangerous child safety terms
INSERT INTO content_denylist (term, category, severity, reason) VALUES
    ('mickey mouse', 'TRADEMARK', 'BLOCK', 'Disney registered trademark. Avoid copyright and trademark infringement.'),
    ('peppa pig', 'TRADEMARK', 'BLOCK', 'Hasbro/eOne registered trademark.'),
    ('cocomelon', 'TRADEMARK', 'BLOCK', 'Moonbug Entertainment registered trademark.'),
    ('frozen', 'TRADEMARK', 'WARN', 'Disney registered trademark when used in context of Elsa character.'),
    ('elsa', 'TRADEMARK', 'BLOCK', 'Disney character. Strictly restricted to prevent ElsaGate and IP strikes.'),
    ('spiderman', 'TRADEMARK', 'BLOCK', 'Marvel/Disney registered trademark.'),
    ('spider-man', 'TRADEMARK', 'BLOCK', 'Marvel/Disney registered trademark.'),
    ('paw patrol', 'TRADEMARK', 'BLOCK', 'Spin Master registered trademark.'),
    ('baby shark', 'TRADEMARK', 'BLOCK', 'Pinkfong registered trademark.'),
    ('disney', 'TRADEMARK', 'BLOCK', 'Walt Disney Company registered trademark.'),
    ('marvel', 'TRADEMARK', 'BLOCK', 'Marvel Characters, Inc. registered trademark.'),
    ('pokemon', 'TRADEMARK', 'BLOCK', 'Nintendo/Pokemon Company registered trademark.'),
    ('pikachu', 'TRADEMARK', 'BLOCK', 'Pokemon Company registered trademark.'),
    ('skibidi toilet', 'CHILD_SAFETY', 'BLOCK', 'Disturbing viral theme unsuitable for kids musical cartoons.'),
    ('huggy wuggy', 'CHILD_SAFETY', 'BLOCK', 'Horror video game character unsuitable for children.'),
    ('poppy playtime', 'CHILD_SAFETY', 'BLOCK', 'Horror game theme restricted under child safety guidelines.')
ON CONFLICT (term) DO NOTHING;

-- 2. Takedown and DMCA Requests Table
CREATE TABLE IF NOT EXISTS takedown_request (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID REFERENCES tenant(id) ON DELETE SET NULL,
    job_id UUID REFERENCES video_job(id) ON DELETE SET NULL,
    youtube_video_id VARCHAR(64),
    claimant_name VARCHAR(255) NOT NULL,
    claimant_email VARCHAR(255) NOT NULL,
    organization VARCHAR(255),
    copyrighted_work_title VARCHAR(500) NOT NULL,
    infringing_url VARCHAR(1000) NOT NULL,
    statement_good_faith BOOLEAN NOT NULL DEFAULT FALSE,
    statement_accuracy BOOLEAN NOT NULL DEFAULT FALSE,
    digital_signature VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING', -- PENDING, APPROVED, REJECTED, RESOLVED
    staff_notes TEXT,
    reviewed_by_staff_id UUID REFERENCES staff_user(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_takedown_request_status ON takedown_request(status);
CREATE INDEX IF NOT EXISTS idx_takedown_request_tenant ON takedown_request(tenant_id);
CREATE INDEX IF NOT EXISTS idx_takedown_request_yt_video ON takedown_request(youtube_video_id);

-- 3. Distribution Target Takedown Flag
ALTER TABLE distribution_target ADD COLUMN IF NOT EXISTS takedown_flagged BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE distribution_target ADD COLUMN IF NOT EXISTS takedown_reason TEXT;
