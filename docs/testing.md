# Testing

## Build and automated checks

Run each block from the repository root in a separate terminal.

```powershell
Set-Location backend
.\mvnw.cmd test
```

Use `mvn test` from `backend/` on Linux or macOS. The suite covers account access boundaries, auth/session rotation, Redis token blacklist fallback, wallet operations, double-entry ledger postings, savings ledger integration, idempotent loyalty rewards, payOS checkout confirmation, and admin filters.

```sh
cd frontend
npm ci
npm run lint
npm run build
```

The frontend lint script checks JavaScript and JSX. Use the browser walkthrough below to verify UI behavior.

## Browser walkthrough

Use a disposable [local demo environment](local-development.md#accounts-and-payment-modes).

1. Create two customer accounts in separate browser profiles. In **Overview**, select **Create wallet** for each account and record both wallet numbers.
2. In the sending account, set a transaction PIN under **Account settings → Password and PIN**. In **Move money → Add money**, verify that confirming a demo checkout credits the wallet and updates **Activity**.
3. Send a small amount to the second wallet. Check that an incorrect PIN leaves both balances unchanged. Confirm with the correct PIN and compare both balances and activity entries.
4. Try sending more than the available balance. Check that the error explains what happened and the balance stays the same.
5. Deposit to and withdraw from **Savings** and verify both balances update consistently with paired ledger entries.
6. Sign in as staff and verify **Accounts** and **Money activity**. Open a customer wallet route with the staff session, and open `/admin` with a customer session to verify workspace redirects.
7. In PostgreSQL, confirm `SELECT * FROM ledger_reconciliation;` returns zero rows.

## Concurrency and ledger check

Use [Ledger operations](ledger-operations.md#isolated-load-and-query-checks) to run `node load-test/ledger-concurrency.mjs` against an isolated demo instance and verify concurrent transfers, idempotent retries, and zero reconciliation issues in PostgreSQL.
