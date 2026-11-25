ALTER TABLE ledger_entries
    ALTER COLUMN wallet_id DROP NOT NULL,
    ALTER COLUMN balance_after DROP NOT NULL,
    ADD COLUMN clearing_account VARCHAR(40),
    ADD CONSTRAINT chk_ledger_entry_account CHECK (
        (wallet_id IS NOT NULL AND clearing_account IS NULL AND balance_after IS NOT NULL)
        OR
        (wallet_id IS NULL AND clearing_account IS NOT NULL AND balance_after IS NULL
            AND clearing_account IN (
                'DEPOSIT_CLEARING', 'DEMO_DEPOSIT_CLEARING',
                'WITHDRAWAL_CLEARING', 'DEMO_BILL_PAYMENT_CLEARING'
            ))
    );

CREATE UNIQUE INDEX uq_ledger_clearing_transaction
    ON ledger_entries (transaction_id) WHERE clearing_account IS NOT NULL;

CREATE VIEW ledger_expected_postings AS
SELECT t.id AS transaction_id, t.status, t.amount, side.entry_type,
       CASE WHEN side.entry_type = 'DEBIT' AND t.type <> 'DEPOSIT' THEN t.source_wallet_id
            WHEN side.entry_type = 'CREDIT' AND t.type IN ('DEPOSIT', 'TRANSFER') THEN t.destination_wallet_id
       END AS wallet_id,
       CASE WHEN side.entry_type = 'DEBIT' AND t.type = 'DEPOSIT'
                 THEN CASE WHEN t.payos_simulated OR t.description = 'PayOS Demo Deposit'
                           THEN 'DEMO_DEPOSIT_CLEARING' ELSE 'DEPOSIT_CLEARING' END
            WHEN side.entry_type = 'CREDIT' AND t.type = 'WITHDRAWAL' THEN 'WITHDRAWAL_CLEARING'
            WHEN side.entry_type = 'CREDIT' AND t.type = 'BILL_PAYMENT' THEN 'DEMO_BILL_PAYMENT_CLEARING'
       END AS clearing_account
FROM transactions t
CROSS JOIN (VALUES ('DEBIT'), ('CREDIT')) AS side(entry_type);

-- Add the counterpart only when the existing posting proves the customer side.
-- Leave incomplete, duplicate and inconsistent historical rows for reconciliation.
INSERT INTO ledger_entries (transaction_id, clearing_account, entry_type, amount, created_at)
SELECT expected.transaction_id, expected.clearing_account, expected.entry_type,
       expected.amount, entry.created_at
FROM ledger_expected_postings expected
JOIN ledger_expected_postings customer
    ON customer.transaction_id = expected.transaction_id AND customer.entry_type <> expected.entry_type
JOIN ledger_entries entry
    ON entry.transaction_id = customer.transaction_id AND entry.entry_type = customer.entry_type
    AND entry.wallet_id = customer.wallet_id AND entry.amount = customer.amount
WHERE expected.status = 'COMPLETED'
  AND expected.clearing_account IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM ledger_entries other
      WHERE other.transaction_id = expected.transaction_id AND other.id <> entry.id
  );

CREATE VIEW ledger_reconciliation AS
WITH postings AS (
    SELECT expected.transaction_id,
           count(entry.id) AS entry_count,
           count(entry.id) FILTER (
               WHERE entry.amount = expected.amount
                 AND entry.wallet_id IS NOT DISTINCT FROM expected.wallet_id
                 AND entry.clearing_account IS NOT DISTINCT FROM expected.clearing_account
           ) AS matching_count,
           count(entry.id) FILTER (WHERE entry.entry_type = 'DEBIT') AS debit_count,
           count(entry.id) FILTER (WHERE entry.entry_type = 'CREDIT') AS credit_count,
           coalesce(sum(entry.amount) FILTER (WHERE entry.entry_type = 'DEBIT'), 0) AS debit_total,
           coalesce(sum(entry.amount) FILTER (WHERE entry.entry_type = 'CREDIT'), 0) AS credit_total
    FROM ledger_expected_postings expected
    LEFT JOIN ledger_entries entry
        ON entry.transaction_id = expected.transaction_id AND entry.entry_type = expected.entry_type
    GROUP BY expected.transaction_id
)
SELECT t.id AS transaction_id, t.transaction_ref, t.type, t.status, t.currency, t.amount,
       p.entry_count, p.debit_total, p.credit_total,
       CASE WHEN t.status <> 'COMPLETED' THEN 'NON_COMPLETED_HAS_POSTINGS'
            WHEN p.entry_count = 0 THEN 'MISSING_POSTINGS'
            WHEN p.debit_total <> p.credit_total THEN 'UNBALANCED_POSTINGS'
            ELSE 'UNEXPECTED_POSTINGS'
       END AS issue
FROM transactions t
JOIN postings p ON p.transaction_id = t.id
WHERE (t.status <> 'COMPLETED' AND p.entry_count > 0)
   OR (t.status = 'COMPLETED' AND
       (p.entry_count <> 2 OR p.matching_count <> 2 OR p.debit_count <> 1 OR p.credit_count <> 1));

CREATE VIEW ledger_clearing_totals AS
SELECT e.clearing_account, t.currency,
       sum(CASE WHEN e.entry_type = 'DEBIT' THEN e.amount ELSE 0 END) AS debit_total,
       sum(CASE WHEN e.entry_type = 'CREDIT' THEN e.amount ELSE 0 END) AS credit_total
FROM ledger_entries e
JOIN transactions t ON t.id = e.transaction_id
WHERE e.clearing_account IS NOT NULL
GROUP BY e.clearing_account, t.currency;
