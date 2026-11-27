-- ============================================================
-- V6__database_audit_improvements.sql
-- Comprehensive Database Audit Improvements:
--   1. Drop redundant & low-cardinality indexes
--   2. Convert TIMESTAMP columns to TIMESTAMPTZ (UTC-safe)
--   3. Add updated_at / completed_at to transactions
--   4. Enforce CHECK, UNIQUE & ledger immutability constraints
--   5. Integrate Savings into Double-Entry Ledger
--   6. Add Composite & Partial Indexes for production queries
--   7. Add loyalty_point_ledger (idempotency) & outbox_events
-- ============================================================

-- ======================== 1. DROP REDUNDANT / LOW-CARDINALITY INDEXES ========================
-- Already backed by UNIQUE constraints in PostgreSQL:
DROP INDEX IF EXISTS idx_users_email;
DROP INDEX IF EXISTS idx_wallets_user_id;
DROP INDEX IF EXISTS idx_wallets_number;
DROP INDEX IF EXISTS idx_txn_idempotency;
DROP INDEX IF EXISTS idx_refresh_token;
DROP INDEX IF EXISTS idx_loyalty_user;
DROP INDEX IF EXISTS idx_savings_user;

-- Low-cardinality or superseded by composite indexes below:
DROP INDEX IF EXISTS idx_txn_type;
DROP INDEX IF EXISTS idx_txn_status;
DROP INDEX IF EXISTS idx_txn_source;
DROP INDEX IF EXISTS idx_txn_dest;
DROP INDEX IF EXISTS idx_ledger_wallet;

-- ======================== 2. TIMESTAMP -> TIMESTAMPTZ ========================
ALTER TABLE users
    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC',
    ALTER COLUMN updated_at TYPE TIMESTAMPTZ USING updated_at AT TIME ZONE 'UTC',
    ALTER COLUMN transaction_pin_hash TYPE VARCHAR(255);

ALTER TABLE wallets
    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC',
    ALTER COLUMN updated_at TYPE TIMESTAMPTZ USING updated_at AT TIME ZONE 'UTC';

ALTER TABLE transactions
    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';

ALTER TABLE ledger_entries
    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';

ALTER TABLE refresh_tokens
    ALTER COLUMN expiry_date TYPE TIMESTAMPTZ USING expiry_date AT TIME ZONE 'UTC',
    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';

ALTER TABLE loyalty_points
    ALTER COLUMN updated_at TYPE TIMESTAMPTZ USING updated_at AT TIME ZONE 'UTC';

ALTER TABLE savings_pockets
    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC',
    ALTER COLUMN updated_at TYPE TIMESTAMPTZ USING updated_at AT TIME ZONE 'UTC';

-- ======================== 3. TRANSACTION LIFECYCLE TIMESTAMPS ========================
ALTER TABLE transactions
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN completed_at TIMESTAMPTZ;

UPDATE transactions
SET updated_at = created_at,
    completed_at = CASE WHEN status = 'COMPLETED' THEN created_at ELSE NULL END;

-- ======================== 4. CASE-INSENSITIVE EMAIL & FK SAFETY ========================
UPDATE users
SET email = LOWER(TRIM(email))
WHERE email <> LOWER(TRIM(email));

CREATE UNIQUE INDEX uq_users_email_lower ON users (LOWER(email));

-- Do not cascade-delete financial savings pockets if a user row is ever deleted:
ALTER TABLE savings_pockets DROP CONSTRAINT IF EXISTS savings_pockets_user_id_fkey;
ALTER TABLE savings_pockets
    ADD CONSTRAINT savings_pockets_user_id_fkey
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT;

-- ======================== 5. SAVINGS DOUBLE-ENTRY & CHECK CONSTRAINTS ========================
ALTER TABLE transactions DROP CONSTRAINT IF EXISTS chk_txn_type;
ALTER TABLE transactions ADD CONSTRAINT chk_txn_type
    CHECK (type IN (
        'DEPOSIT', 'WITHDRAWAL', 'TRANSFER', 'BILL_PAYMENT',
        'SAVINGS_DEPOSIT', 'SAVINGS_WITHDRAWAL'
    ));

ALTER TABLE transactions ADD CONSTRAINT chk_txn_wallets_by_type CHECK (
    (type = 'DEPOSIT'            AND source_wallet_id IS NULL     AND destination_wallet_id IS NOT NULL) OR
    (type = 'SAVINGS_WITHDRAWAL' AND source_wallet_id IS NULL     AND destination_wallet_id IS NOT NULL) OR
    (type = 'WITHDRAWAL'         AND source_wallet_id IS NOT NULL AND destination_wallet_id IS NULL)     OR
    (type = 'BILL_PAYMENT'       AND source_wallet_id IS NOT NULL AND destination_wallet_id IS NULL)     OR
    (type = 'SAVINGS_DEPOSIT'    AND source_wallet_id IS NOT NULL AND destination_wallet_id IS NULL)     OR
    (type = 'TRANSFER'           AND source_wallet_id IS NOT NULL AND destination_wallet_id IS NOT NULL
                                 AND source_wallet_id <> destination_wallet_id)
);

ALTER TABLE transactions ADD CONSTRAINT chk_txn_payos_amount_positive
    CHECK (payos_amount_vnd IS NULL OR payos_amount_vnd > 0);

ALTER TABLE loyalty_points ADD CONSTRAINT chk_loyalty_points_non_negative
    CHECK (points >= 0);

ALTER TABLE savings_pockets ADD CONSTRAINT chk_savings_interest_rate
    CHECK (interest_rate >= 0 AND interest_rate <= 100);

ALTER TABLE ledger_entries DROP CONSTRAINT IF EXISTS chk_ledger_entry_account;
ALTER TABLE ledger_entries ADD CONSTRAINT chk_ledger_entry_account CHECK (
    (wallet_id IS NOT NULL AND clearing_account IS NULL AND balance_after IS NOT NULL)
    OR
    (wallet_id IS NULL AND clearing_account IS NOT NULL AND balance_after IS NULL
        AND clearing_account IN (
            'DEPOSIT_CLEARING', 'DEMO_DEPOSIT_CLEARING',
            'WITHDRAWAL_CLEARING', 'DEMO_BILL_PAYMENT_CLEARING',
            'SAVINGS_POOL_CLEARING'
        ))
);

CREATE UNIQUE INDEX uq_ledger_wallet_txn_side
    ON ledger_entries (transaction_id, wallet_id, entry_type)
    WHERE wallet_id IS NOT NULL;

CREATE UNIQUE INDEX uq_txn_payos_link_id
    ON transactions (payos_payment_link_id)
    WHERE payos_payment_link_id IS NOT NULL;

-- Update reconciliation expected postings view to include savings movements
CREATE OR REPLACE VIEW ledger_expected_postings AS
SELECT t.id AS transaction_id, t.status, t.amount, side.entry_type,
       CASE WHEN side.entry_type = 'DEBIT' AND t.type IN ('WITHDRAWAL', 'TRANSFER', 'BILL_PAYMENT', 'SAVINGS_DEPOSIT')
                 THEN t.source_wallet_id
            WHEN side.entry_type = 'CREDIT' AND t.type IN ('DEPOSIT', 'TRANSFER', 'SAVINGS_WITHDRAWAL')
                 THEN t.destination_wallet_id
       END AS wallet_id,
       CASE WHEN side.entry_type = 'DEBIT' AND t.type = 'DEPOSIT'
                 THEN CASE WHEN t.payos_simulated OR t.description = 'PayOS Demo Deposit'
                           THEN 'DEMO_DEPOSIT_CLEARING' ELSE 'DEPOSIT_CLEARING' END
            WHEN side.entry_type = 'DEBIT' AND t.type = 'SAVINGS_WITHDRAWAL' THEN 'SAVINGS_POOL_CLEARING'
            WHEN side.entry_type = 'CREDIT' AND t.type = 'WITHDRAWAL' THEN 'WITHDRAWAL_CLEARING'
            WHEN side.entry_type = 'CREDIT' AND t.type = 'BILL_PAYMENT' THEN 'DEMO_BILL_PAYMENT_CLEARING'
            WHEN side.entry_type = 'CREDIT' AND t.type = 'SAVINGS_DEPOSIT' THEN 'SAVINGS_POOL_CLEARING'
       END AS clearing_account
FROM transactions t
CROSS JOIN (VALUES ('DEBIT'), ('CREDIT')) AS side(entry_type);

-- Enforce immutability of ledger_entries at database level
CREATE OR REPLACE FUNCTION prevent_ledger_mutation() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'ledger_entries is immutable: % is not allowed', TG_OP;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_ledger_immutable ON ledger_entries;
CREATE TRIGGER trg_ledger_immutable
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION prevent_ledger_mutation();

-- ======================== 6. COMPOSITE & PARTIAL INDEXES ========================
CREATE INDEX idx_txn_source_created
    ON transactions (source_wallet_id, created_at DESC, id DESC)
    WHERE source_wallet_id IS NOT NULL;

CREATE INDEX idx_txn_dest_created
    ON transactions (destination_wallet_id, created_at DESC, id DESC)
    WHERE destination_wallet_id IS NOT NULL;

CREATE INDEX idx_txn_completed_created_amount
    ON transactions (created_at DESC, amount DESC)
    WHERE status = 'COMPLETED';

CREATE INDEX idx_txn_type_status_created
    ON transactions (type, status, created_at DESC, id DESC);

CREATE INDEX idx_ledger_wallet_created
    ON ledger_entries (wallet_id, created_at DESC, id DESC)
    WHERE wallet_id IS NOT NULL;

CREATE INDEX idx_ledger_clearing_account
    ON ledger_entries (clearing_account, transaction_id)
    WHERE clearing_account IS NOT NULL;

CREATE INDEX idx_refresh_user_active
    ON refresh_tokens (user_id)
    WHERE revoked = FALSE;

CREATE INDEX idx_refresh_expiry
    ON refresh_tokens (expiry_date);

-- ======================== 7. IDEMPOTENT LOYALTY LEDGER ========================
CREATE TABLE loyalty_point_ledger (
    id              BIGSERIAL       PRIMARY KEY,
    user_id         BIGINT          NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    transaction_ref VARCHAR(50)     NOT NULL UNIQUE,
    points_delta    BIGINT          NOT NULL CHECK (points_delta <> 0),
    reason          VARCHAR(100)    NOT NULL,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_loyalty_ledger_user_created
    ON loyalty_point_ledger (user_id, created_at DESC);

-- ======================== 8. TRANSACTIONAL OUTBOX EVENTS ========================
CREATE TABLE outbox_events (
    id              UUID            PRIMARY KEY,
    aggregate_type  VARCHAR(50)     NOT NULL,
    aggregate_id    VARCHAR(100)    NOT NULL,
    event_type      VARCHAR(100)    NOT NULL,
    payload         TEXT            NOT NULL,
    status          VARCHAR(20)     NOT NULL DEFAULT 'PENDING'
                    CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED')),
    retry_count     INT             NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at    TIMESTAMPTZ
);

CREATE INDEX idx_outbox_pending
    ON outbox_events (created_at ASC)
    WHERE status = 'PENDING';
