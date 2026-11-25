# Testing

## Build and automated checks

Run each block from the repository root in a separate terminal.

```powershell
Set-Location backend
.\mvnw.cmd test
```

Use `mvn test` from `backend/` on Linux or macOS. The suite covers account access, service validation, wallet and ledger operations, checkout confirmation, and locking behavior.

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
5. Sign in as staff and verify **Accounts** and **Money activity**. Open a customer wallet route with the staff session, and open `/admin` with a customer session to verify the workspace redirects.
6. In the staff transaction list, check that the transfer has a single reference. In PostgreSQL, check its two entries and confirm that the reconciliation view has no issue for that transaction.

## Load and data checks

- Run `k6 run load-test/load-test.js` from the repository root against a disposable demo backend on port 8080. The script registers accounts, adds simulated funds, and sends transfers. Use a separate database and disable the app rate limit only on that isolated instance if you want to measure throughput without throttling.
- Use [Ledger operations](ledger-operations.md#isolated-load-and-query-checks) for the targeted concurrency run, PostgreSQL and Redis balance comparison, and query plan checks. The recorded local sample is a reproducible baseline for that fixture.
