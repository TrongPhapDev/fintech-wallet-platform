ALTER TABLE transactions
    ADD COLUMN payos_amount_vnd BIGINT,
    ADD COLUMN payos_payment_link_id VARCHAR(100),
    ADD COLUMN payos_checkout_url VARCHAR(2048),
    ADD COLUMN payos_simulated BOOLEAN NOT NULL DEFAULT FALSE;

-- Existing checkouts can still be reconciled using a verified provider callback.
-- The old checkout code truncated the USD-to-VND conversion to a whole dong.
UPDATE transactions
SET payos_amount_vnd = TRUNC(amount * 25000)::BIGINT
WHERE type = 'DEPOSIT'
  AND status = 'PENDING'
  AND description = 'PayOS Deposit'
  AND source_wallet_id IS NULL
  AND destination_wallet_id IS NOT NULL
  AND currency = 'USD'
  AND amount * 25000 >= 1;
