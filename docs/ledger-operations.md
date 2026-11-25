# Ledger operations

The ledger follows the app's existing wallet convention. A debit reduces the wallet and a credit increases it. Each completed operation below posts both sides in the same PostgreSQL transaction as the balance change. Amounts are recorded in the transaction currency. Clearing accounts have no customer wallet or wallet balance snapshot.

| Operation | Debit | Credit |
| --- | --- | --- |
| Transfer | Sending wallet | Receiving wallet |
| Deposit | `DEPOSIT_CLEARING` | Customer wallet |
| Demo deposit | `DEMO_DEPOSIT_CLEARING` | Customer wallet |
| Withdrawal | Customer wallet | `WITHDRAWAL_CLEARING` |
| Demo bill payment | Customer wallet | `DEMO_BILL_PAYMENT_CLEARING` |

Clearing postings record movements inside the app's ledger. A withdrawal posting records the wallet debit. Use an external payout record to establish that a payout has settled. Savings is outside this ledger flow and still has its own balance records.

## Reconciliation

Run these queries with access to the database. The first lists missing, unbalanced or unexpected postings, including postings on transactions that are not completed. The second groups clearing totals by account and currency.

```sql
SELECT transaction_ref, type, status, currency, amount,
       debit_total, credit_total, issue
FROM ledger_reconciliation
ORDER BY transaction_id;

SELECT clearing_account, currency, debit_total, credit_total
FROM ledger_clearing_totals
ORDER BY clearing_account, currency;
```

For real PayOS deposits, match each PayOS order and payment link against the provider export. Compare the provider's VND amount with `payos_amount_vnd` and use the transaction amount separately as the wallet credit. Review missing link IDs individually for legacy orders.

```sql
SELECT t.id AS order_code, t.payos_payment_link_id, t.payos_amount_vnd,
       t.transaction_ref, t.amount AS wallet_amount, t.currency AS wallet_currency
FROM transactions t
JOIN ledger_entries e ON e.transaction_id = t.id AND e.clearing_account = 'DEPOSIT_CLEARING'
WHERE t.status = 'COMPLETED' AND t.payos_amount_vnd IS NOT NULL
ORDER BY t.id;
```

Keep the original postings when investigating a difference. Record a correction through an approved compensating entry once the underlying event has been verified.

## Migration and cutover

1. Back up the database and rehearsal-test the migration against a copy. Record wallet balances and existing ledger counts.
2. Pause money writes and stop old backend instances before restarting with the new binary. Supply a unique `JWT_SECRET` for the target environment through its secret configuration.
3. Flyway V5 will add the clearing side only when a completed historical transaction has exactly one existing posting that matches the expected wallet, direction and amount. The migration preserves existing entries and wallet balances. Transactions with incomplete or contradictory evidence appear in `ledger_reconciliation` for review.
4. Compare the post-migration balances and reconciliation results with the baseline. Resume writes once the new version is running on all instances. Rehearse rollback from the backup before cutover. If writes have resumed, preserve or replay those writes before restoring any earlier snapshot.

## Isolated load and query checks

Start PostgreSQL, Redis and the backend on separate loopback ports using a disposable database, a test-only JWT secret and PayOS mock mode. Set `APP_DEMO_ENABLED=true` and all three PayOS keys to `mock`. Disable rate limiting only on this test instance so the test can exercise the wallet locks. The script registers disposable accounts, submits concurrent requests, and checks responses and final balances.

```powershell
$env:LEDGER_TEST_DEMO = 'true'
$env:LEDGER_TEST_REDIS_PORT = '56379'
node load-test/ledger-concurrency.mjs http://127.0.0.1:58080
```

`LEDGER_TEST_REDIS_PORT` enables a direct check that the five cached balances match the final API balances.

Use the returned run ID to verify the database. The expected counts are 43 completed transactions, 86 postings and zero reconciliation issues for the run.

```sql
-- Set run_id with psql's -v run_id=<id> option.
SELECT count(DISTINCT t.id) AS completed,
       count(e.id) AS postings,
       count(DISTINCT r.transaction_id) AS reconciliation_issues
FROM transactions t
LEFT JOIN ledger_entries e ON e.transaction_id = t.id
LEFT JOIN ledger_reconciliation r ON r.transaction_id = t.id
WHERE t.status = 'COMPLETED'
  AND (t.idempotency_key LIKE 'ledger-' || :'run_id' || '-%'
       OR t.idempotency_key LIKE 'payos:%:ledger-' || :'run_id' || '-%');
```

For query profiling, load representative wallets and transactions into an isolated database, run `ANALYZE`, and use `EXPLAIN (ANALYZE, BUFFERS)` for wallet history, history search, the admin activity list and the admin high-value count. In the local PostgreSQL 16 fixture with 30,000 transactions and 1,000 wallets, the history search went from a sequential scan at 24.9 ms to a scan using the source and destination indexes at 1.3 ms. The plain history page took 0.8 ms, the admin first page 0.4 ms and the high-value count 0.7 ms. These are local SQL execution times with buffers already cached.

The concurrency fixture used PostgreSQL 16.4, Redis 2.8.19, and mock PayOS. The 32 concurrent transfers targeted the same wallet. The run recorded 55 timed requests, six lock retries and a 5.13 s p95 including retries. Final balances matched Redis, and PostgreSQL reconciliation returned zero issues for the run. The isolated configuration had reduced bcrypt cost and a disconnected Kafka broker with a short producer timeout.
