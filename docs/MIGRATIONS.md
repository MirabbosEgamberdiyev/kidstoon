# Zero-Downtime Database Migration Guide (Expand & Contract Pattern)

This guide documents the mandatory zero-downtime database schema evolution protocol for **KidsToon Studio** using PostgreSQL and Flyway.

---

## 1. Core Principles

To ensure zero service interruptions for continuous cartoon video generation pipelines, all database modifications must follow the **Expand/Contract Pattern**:

```
[Phase 1: Expand]     -->  [Phase 2: Dual-Write]  -->  [Phase 3: Backfill]  -->  [Phase 4: Contract]
Add new columns/tables     App writes to both          Sync legacy records       Drop old column/table
(always nullable/defaults) old and new schemas         via background task       (subsequent release)
```

### Strict Engineering Rules:
1. **Never drop or rename a column or table in a single migration.**
2. **Never add a `NOT NULL` column without a default value** on tables with existing data.
3. **Never add an un-indexed foreign key** on high-throughput tables (`distribution_target`, `credit_ledger`, `video_job`).
4. **Always create indexes concurrently:** `CREATE INDEX CONCURRENTLY` to avoid acquiring exclusive write locks on production tables.
5. **Always provide backward compatibility:** Older pods running prior releases must continue functioning seamlessly while a rolling update is in progress.

---

## 2. Step-by-Step Implementation Example

### Scenario: Changing `user_account.display_name` to `first_name` and `last_name`

#### Step 1: Expand (Release N)
Write Flyway migration adding the new columns as nullable:
```sql
-- V11__expand_user_name_fields.sql
ALTER TABLE user_account ADD COLUMN IF NOT EXISTS first_name VARCHAR(100);
ALTER TABLE user_account ADD COLUMN IF NOT EXISTS last_name VARCHAR(100);
```
*Application code in Release N:*
- Writes to both `display_name` and `first_name`/`last_name`.
- Reads from `first_name` if present, falling back to `display_name`.

#### Step 2: Backfill (Release N Maintenance)
Run an idempotent batch job or SQL script to populate existing rows:
```sql
UPDATE user_account 
SET first_name = split_part(display_name, ' ', 1),
    last_name = substr(display_name, length(split_part(display_name, ' ', 1)) + 2)
WHERE first_name IS NULL;
```

#### Step 3: Contract (Release N + 1)
Deploy Release N+1 where application code only reads and writes `first_name`/`last_name`. The old `display_name` field is no longer referenced in Java entities.

#### Step 4: Cleanup (Release N + 2)
Once Release N+1 is fully rolled out and verified, drop the legacy column:
```sql
-- V12__contract_drop_legacy_display_name.sql
ALTER TABLE user_account DROP COLUMN IF EXISTS display_name;
```

---

## 3. High-Traffic Tables & Lock Timeout Best Practices

PostgreSQL tables such as `credit_ledger`, `staff_audit_log`, and `video_job` process frequent concurrent transactions. Always configure lock timeouts in migrations:

```sql
SET lock_timeout = '3s';
SET statement_timeout = '60s';

-- Perform schema alteration
ALTER TABLE video_job ADD COLUMN IF NOT EXISTS priority_score INT DEFAULT 0;
```
If the lock cannot be acquired within 3 seconds, Flyway aborts the migration rather than queueing behind active transactions and starving incoming HTTP requests.
