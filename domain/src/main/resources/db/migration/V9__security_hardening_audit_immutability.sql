-- ===================================================================
-- V9: Security Hardening: Append-Only Immutable Audit Logs & Hash Chaining
-- OWASP ASVS Level 2 - Section 8: Cryptographic verification of audit records
-- ===================================================================

-- 1. Add Cryptographic Hash Chaining columns to staff_audit_log
ALTER TABLE staff_audit_log
    ADD COLUMN IF NOT EXISTS previous_hash VARCHAR(64),
    ADD COLUMN IF NOT EXISTS record_hash VARCHAR(64);

-- 2. Add Hash column to credit_ledger
ALTER TABLE credit_ledger
    ADD COLUMN IF NOT EXISTS previous_hash VARCHAR(64),
    ADD COLUMN IF NOT EXISTS record_hash VARCHAR(64);

-- 3. Stored Procedure: Prevent any UPDATE or DELETE on Audit and Financial Ledgers
CREATE OR REPLACE FUNCTION prevent_audit_log_modification()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'OWASP ASVS Violation: Audit logs and financial ledgers are append-only and immutable. UPDATE and DELETE operations are forbidden.';
END;
$$ LANGUAGE plpgsql;

-- 4. Triggers to enforce immutability at the PostgreSQL database engine level
DROP TRIGGER IF EXISTS trg_staff_audit_log_immutable ON staff_audit_log;
CREATE TRIGGER trg_staff_audit_log_immutable
    BEFORE UPDATE OR DELETE ON staff_audit_log
    FOR EACH ROW
    EXECUTE FUNCTION prevent_audit_log_modification();

DROP TRIGGER IF EXISTS trg_credit_ledger_immutable ON credit_ledger;
CREATE TRIGGER trg_credit_ledger_immutable
    BEFORE UPDATE OR DELETE ON credit_ledger
    FOR EACH ROW
    EXECUTE FUNCTION prevent_audit_log_modification();

-- 5. Indexes for audit hash verification
CREATE INDEX IF NOT EXISTS idx_staff_audit_log_hash ON staff_audit_log(record_hash);
CREATE INDEX IF NOT EXISTS idx_credit_ledger_hash ON credit_ledger(record_hash);
