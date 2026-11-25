-- ==============================================================================
-- KidsToon Studio — Flyway Migration V5: Billing, Credits, Plans, and Subscriptions
-- PostgreSQL 16
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- 1. Plans Table
-- ------------------------------------------------------------------------------
CREATE TABLE plan (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(64) UNIQUE NOT NULL, -- FREE, CREATOR, STUDIO, ENTERPRISE
    name_uz VARCHAR(255) NOT NULL,
    name_ru VARCHAR(255) NOT NULL,
    name_en VARCHAR(255) NOT NULL,
    monthly_price_uzs NUMERIC(15, 2) NOT NULL DEFAULT 0,
    monthly_price_usd NUMERIC(10, 2) NOT NULL DEFAULT 0,
    monthly_credits BIGINT NOT NULL DEFAULT 0,
    max_channels INT NOT NULL DEFAULT 1,
    max_parallel_jobs INT NOT NULL DEFAULT 1,
    max_video_seconds INT NOT NULL DEFAULT 60,
    allowed_formats TEXT[] NOT NULL DEFAULT '{"YOUTUBE_16_9"}',
    priority INT NOT NULL DEFAULT 1,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- Seed Default Plans
INSERT INTO plan (
    id, code, name_uz, name_ru, name_en,
    monthly_price_uzs, monthly_price_usd, monthly_credits,
    max_channels, max_parallel_jobs, max_video_seconds,
    allowed_formats, priority, active
) VALUES
(
    '10000000-0000-0000-0000-000000000001',
    'FREE',
    'Bepul',
    'Бесплатный',
    'Free',
    0,
    0,
    30,
    1,
    1,
    60,
    ARRAY['YOUTUBE_16_9'],
    1,
    TRUE
),
(
    '10000000-0000-0000-0000-000000000002',
    'CREATOR',
    'Ijodkor',
    'Создатель',
    'Creator',
    150000,
    15.00,
    300,
    3,
    2,
    180,
    ARRAY['YOUTUBE_16_9', 'SHORTS_9_16'],
    5,
    TRUE
),
(
    '10000000-0000-0000-0000-000000000003',
    'STUDIO',
    'Studiya',
    'Студия',
    'Studio',
    450000,
    45.00,
    1000,
    10,
    5,
    300,
    ARRAY['YOUTUBE_16_9', 'SHORTS_9_16', 'SQUARE_1_1'],
    10,
    TRUE
),
(
    '10000000-0000-0000-0000-000000000004',
    'ENTERPRISE',
    'Korporativ',
    'Корпоративный',
    'Enterprise',
    1500000,
    120.00,
    5000,
    50,
    20,
    600,
    ARRAY['YOUTUBE_16_9', 'SHORTS_9_16', 'SQUARE_1_1', 'PORTRAIT_4_5'],
    20,
    TRUE
)
ON CONFLICT (code) DO NOTHING;

-- ------------------------------------------------------------------------------
-- 2. Credit Account Table (Per Tenant Balance)
-- ------------------------------------------------------------------------------
CREATE TABLE credit_account (
    tenant_id UUID PRIMARY KEY REFERENCES tenant(id) ON DELETE CASCADE,
    balance BIGINT NOT NULL DEFAULT 0 CHECK (balance >= 0),
    lifetime_granted BIGINT NOT NULL DEFAULT 0,
    lifetime_spent BIGINT NOT NULL DEFAULT 0,
    last_grant_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

-- Backfill initial credit accounts for all existing tenants with FREE monthly quota
INSERT INTO credit_account (tenant_id, balance, lifetime_granted, lifetime_spent, last_grant_at)
SELECT id, 30, 30, 0, CURRENT_TIMESTAMP
FROM tenant
ON CONFLICT (tenant_id) DO NOTHING;

-- ------------------------------------------------------------------------------
-- 3. Credit Ledger Table (Append-only Audit Log)
-- ------------------------------------------------------------------------------
CREATE TABLE credit_ledger (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    delta BIGINT NOT NULL,
    balance_after BIGINT NOT NULL CHECK (balance_after >= 0),
    reason VARCHAR(64) NOT NULL, -- PLAN_GRANT, PURCHASE, JOB_RESERVE, JOB_CAPTURE, JOB_REFUND, ADMIN_ADJUST, EXPIRY, PROMO
    job_id UUID REFERENCES video_job(id) ON DELETE SET NULL,
    payment_id UUID,
    description TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_credit_ledger_tenant_created ON credit_ledger(tenant_id, created_at DESC);
CREATE INDEX idx_credit_ledger_job ON credit_ledger(job_id) WHERE job_id IS NOT NULL;

-- Backfill initial ledger record for existing tenants
INSERT INTO credit_ledger (tenant_id, delta, balance_after, reason, description)
SELECT id, 30, 30, 'PLAN_GRANT', 'Initial welcome credits for Free plan'
FROM tenant
ON CONFLICT DO NOTHING;

-- ------------------------------------------------------------------------------
-- 4. Subscription Table
-- ------------------------------------------------------------------------------
CREATE TABLE subscription (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    plan_id UUID NOT NULL REFERENCES plan(id),
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE', -- TRIALING, ACTIVE, PAST_DUE, CANCELED, UNPAID
    current_period_start TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    current_period_end TIMESTAMPTZ NOT NULL DEFAULT (CURRENT_TIMESTAMP + INTERVAL '30 days'),
    cancel_at_period_end BOOLEAN NOT NULL DEFAULT FALSE,
    canceled_at TIMESTAMPTZ,
    payment_provider VARCHAR(32), -- PAYME, CLICK, STRIPE
    external_subscription_id VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_subscription_tenant ON subscription(tenant_id);
CREATE INDEX idx_subscription_status ON subscription(status);

-- Backfill subscription for existing tenants
INSERT INTO subscription (tenant_id, plan_id, status, current_period_start, current_period_end)
SELECT id, '10000000-0000-0000-0000-000000000001', 'ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP + INTERVAL '30 days'
FROM tenant
ON CONFLICT DO NOTHING;

-- ------------------------------------------------------------------------------
-- 5. Promo Codes & Redemptions
-- ------------------------------------------------------------------------------
CREATE TABLE promo_code (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(64) UNIQUE NOT NULL,
    credits_reward BIGINT NOT NULL,
    max_uses INT NOT NULL DEFAULT 100,
    current_uses INT NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE promo_redemption (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    promo_code_id UUID NOT NULL REFERENCES promo_code(id) ON DELETE CASCADE,
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    user_id UUID REFERENCES user_account(id) ON DELETE SET NULL,
    device_fingerprint VARCHAR(255),
    ip_address VARCHAR(100),
    redeemed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_promo_tenant UNIQUE (promo_code_id, tenant_id)
);

CREATE INDEX idx_promo_redemption_tenant ON promo_redemption(tenant_id);

-- Seed Welcome Promo
INSERT INTO promo_code (id, code, credits_reward, max_uses, current_uses, expires_at, active)
VALUES (
    '20000000-0000-0000-0000-000000000001',
    'WELCOME100',
    100,
    10000,
    0,
    CURRENT_TIMESTAMP + INTERVAL '365 days',
    TRUE
)
ON CONFLICT (code) DO NOTHING;

-- ------------------------------------------------------------------------------
-- 6. Video Job Credit Columns
-- ------------------------------------------------------------------------------
ALTER TABLE video_job ADD COLUMN IF NOT EXISTS credits_reserved BIGINT NOT NULL DEFAULT 0;
ALTER TABLE video_job ADD COLUMN IF NOT EXISTS credits_charged BIGINT NOT NULL DEFAULT 0;

-- ------------------------------------------------------------------------------
-- 7. PostgreSQL Row-Level Security (RLS) Policies
-- ------------------------------------------------------------------------------
ALTER TABLE credit_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE credit_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscription ENABLE ROW LEVEL SECURITY;
ALTER TABLE promo_redemption ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename = 'credit_account' AND policyname = 'tenant_isolation_credit_account') THEN
        CREATE POLICY tenant_isolation_credit_account ON credit_account
            USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename = 'credit_ledger' AND policyname = 'tenant_isolation_credit_ledger') THEN
        CREATE POLICY tenant_isolation_credit_ledger ON credit_ledger
            USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename = 'subscription' AND policyname = 'tenant_isolation_subscription') THEN
        CREATE POLICY tenant_isolation_subscription ON subscription
            USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename = 'promo_redemption' AND policyname = 'tenant_isolation_promo_redemption') THEN
        CREATE POLICY tenant_isolation_promo_redemption ON promo_redemption
            USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID);
    END IF;
END $$;
