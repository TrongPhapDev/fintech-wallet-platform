-- ============================================================
-- V1__init_schema.sql
-- Fintech Wallet Platform - Initial Database Schema
-- ============================================================

-- ======================== USERS ========================
CREATE TABLE users (
    id              BIGSERIAL       PRIMARY KEY,
    email           VARCHAR(255)    NOT NULL UNIQUE,
    password_hash   VARCHAR(255)    NOT NULL,
    full_name       VARCHAR(100)    NOT NULL,
    phone           VARCHAR(20),
    role            VARCHAR(20)     NOT NULL DEFAULT 'USER',
    is_active       BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_users_email ON users(email);

-- ======================== WALLETS ========================
CREATE TABLE wallets (
    id              BIGSERIAL       PRIMARY KEY,
    user_id         BIGINT          NOT NULL UNIQUE REFERENCES users(id),
    wallet_number   VARCHAR(20)     NOT NULL UNIQUE,
    currency        VARCHAR(3)      NOT NULL DEFAULT 'USD',
    balance         DECIMAL(19,4)   NOT NULL DEFAULT 0.0000,
    version         BIGINT          NOT NULL DEFAULT 0,
    is_active       BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_wallets_user_id ON wallets(user_id);
CREATE INDEX idx_wallets_number ON wallets(wallet_number);

-- ======================== TRANSACTIONS ========================
CREATE TABLE transactions (
    id                      BIGSERIAL       PRIMARY KEY,
    transaction_ref         VARCHAR(50)     NOT NULL UNIQUE,
    idempotency_key         VARCHAR(100)    NOT NULL UNIQUE,
    source_wallet_id        BIGINT          REFERENCES wallets(id),
    destination_wallet_id   BIGINT          REFERENCES wallets(id),
    type                    VARCHAR(20)     NOT NULL,
    status                  VARCHAR(20)     NOT NULL DEFAULT 'PENDING',
    amount                  DECIMAL(19,4)   NOT NULL,
    currency                VARCHAR(3)      NOT NULL DEFAULT 'USD',
    description             VARCHAR(500),
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_txn_source ON transactions(source_wallet_id);
CREATE INDEX idx_txn_dest ON transactions(destination_wallet_id);
CREATE INDEX idx_txn_created ON transactions(created_at DESC);
CREATE INDEX idx_txn_idempotency ON transactions(idempotency_key);
CREATE INDEX idx_txn_type ON transactions(type);
CREATE INDEX idx_txn_status ON transactions(status);

-- ======================== LEDGER ENTRIES ========================
-- Double-entry accounting: every transaction creates 2 entries (DEBIT + CREDIT)
CREATE TABLE ledger_entries (
    id              BIGSERIAL       PRIMARY KEY,
    transaction_id  BIGINT          NOT NULL REFERENCES transactions(id),
    wallet_id       BIGINT          NOT NULL REFERENCES wallets(id),
    entry_type      VARCHAR(10)     NOT NULL,
    amount          DECIMAL(19,4)   NOT NULL,
    balance_after   DECIMAL(19,4)   NOT NULL,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_ledger_txn ON ledger_entries(transaction_id);
CREATE INDEX idx_ledger_wallet ON ledger_entries(wallet_id);
CREATE INDEX idx_ledger_created ON ledger_entries(created_at DESC);

-- ======================== REFRESH TOKENS ========================
CREATE TABLE refresh_tokens (
    id          BIGSERIAL       PRIMARY KEY,
    user_id     BIGINT          NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token       VARCHAR(500)    NOT NULL UNIQUE,
    expiry_date TIMESTAMP       NOT NULL,
    revoked     BOOLEAN         NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_refresh_token ON refresh_tokens(token);
CREATE INDEX idx_refresh_user ON refresh_tokens(user_id);

-- ======================== CONSTRAINTS ========================
-- Ensure amount is always positive
ALTER TABLE transactions ADD CONSTRAINT chk_txn_amount_positive CHECK (amount > 0);
ALTER TABLE ledger_entries ADD CONSTRAINT chk_ledger_amount_positive CHECK (amount > 0);
ALTER TABLE wallets ADD CONSTRAINT chk_wallet_balance_non_negative CHECK (balance >= 0);

-- Ensure valid types
ALTER TABLE transactions ADD CONSTRAINT chk_txn_type
    CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER'));
ALTER TABLE transactions ADD CONSTRAINT chk_txn_status
    CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED', 'REVERSED'));
ALTER TABLE ledger_entries ADD CONSTRAINT chk_entry_type
    CHECK (entry_type IN ('DEBIT', 'CREDIT'));
ALTER TABLE users ADD CONSTRAINT chk_user_role
    CHECK (role IN ('USER', 'ADMIN'));
