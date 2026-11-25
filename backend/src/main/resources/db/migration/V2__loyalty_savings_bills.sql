-- ============================================================
-- V2__loyalty_savings_bills.sql
-- Fintech Wallet Platform - Schema Expansion
-- ============================================================

-- 1. Alter transaction type check constraint to include BILL_PAYMENT
ALTER TABLE transactions DROP CONSTRAINT chk_txn_type;
ALTER TABLE transactions ADD CONSTRAINT chk_txn_type
    CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER', 'BILL_PAYMENT'));

-- 2. Create loyalty_points table
CREATE TABLE loyalty_points (
    id              BIGSERIAL       PRIMARY KEY,
    user_id         BIGINT          NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    points          BIGINT          NOT NULL DEFAULT 0,
    updated_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_loyalty_user ON loyalty_points(user_id);

-- 3. Create savings_pockets table
CREATE TABLE savings_pockets (
    id              BIGSERIAL       PRIMARY KEY,
    user_id         BIGINT          NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    balance         DECIMAL(19,4)   NOT NULL DEFAULT 0.0000,
    interest_rate   DECIMAL(5,2)    NOT NULL DEFAULT 6.00,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_savings_user ON savings_pockets(user_id);

-- Ensure savings pocket balance is never negative
ALTER TABLE savings_pockets ADD CONSTRAINT chk_savings_balance_non_negative CHECK (balance >= 0);
