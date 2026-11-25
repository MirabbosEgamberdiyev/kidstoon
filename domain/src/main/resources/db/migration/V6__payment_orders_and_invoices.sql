-- ==============================================================================
-- KidsToon Studio — Flyway Migration V6: Payment Orders and Invoices
-- PostgreSQL 16
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- 1. Payment Orders Table
-- ------------------------------------------------------------------------------
CREATE TABLE payment_order (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    user_id UUID REFERENCES user_account(id) ON DELETE SET NULL,
    provider VARCHAR(32) NOT NULL, -- PAYME, CLICK, STRIPE
    external_transaction_id VARCHAR(255),
    idempotency_key VARCHAR(255) UNIQUE NOT NULL,
    amount NUMERIC(15, 2) NOT NULL,
    currency VARCHAR(10) NOT NULL DEFAULT 'UZS', -- UZS, USD
    credits_amount BIGINT NOT NULL DEFAULT 0,
    plan_id UUID REFERENCES plan(id),
    order_type VARCHAR(32) NOT NULL DEFAULT 'CREDIT_PACK', -- CREDIT_PACK, SUBSCRIPTION
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING', -- PENDING, PERFORMED, CANCELLED, FAILED
    state INT NOT NULL DEFAULT 0, -- Provider specific state machine (e.g. Payme state 1, 2, -1, -2)
    perform_time TIMESTAMPTZ,
    cancel_time TIMESTAMPTZ,
    cancel_reason INT,
    metadata JSONB NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_payment_order_tenant ON payment_order(tenant_id, created_at DESC);
CREATE INDEX idx_payment_order_provider_external ON payment_order(provider, external_transaction_id);
CREATE INDEX idx_payment_order_status ON payment_order(status);

-- ------------------------------------------------------------------------------
-- 2. Invoices Table
-- ------------------------------------------------------------------------------
CREATE TABLE invoice (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(id) ON DELETE CASCADE,
    payment_order_id UUID REFERENCES payment_order(id) ON DELETE SET NULL,
    invoice_number VARCHAR(64) UNIQUE NOT NULL, -- e.g. INV-2026-00001
    amount NUMERIC(15, 2) NOT NULL,
    currency VARCHAR(10) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PAID', -- PAID, VOID, REFUNDED
    recipient_name VARCHAR(255) NOT NULL,
    recipient_tax_id VARCHAR(50), -- INN / JShShIR
    recipient_address TEXT,
    items JSONB NOT NULL DEFAULT '[]', -- JSON array of line items
    fiscal_sign VARCHAR(255),
    fiscal_receipt_url TEXT,
    pdf_s3_key VARCHAR(500),
    paid_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_invoice_tenant ON invoice(tenant_id, created_at DESC);
CREATE INDEX idx_invoice_number ON invoice(invoice_number);

-- ------------------------------------------------------------------------------
-- 3. PostgreSQL Row-Level Security (RLS) Policies
-- ------------------------------------------------------------------------------
ALTER TABLE payment_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE invoice ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename = 'payment_order' AND policyname = 'tenant_isolation_payment_order') THEN
        CREATE POLICY tenant_isolation_payment_order ON payment_order
            USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename = 'invoice' AND policyname = 'tenant_isolation_invoice') THEN
        CREATE POLICY tenant_isolation_invoice ON invoice
            USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::UUID);
    END IF;
END $$;
