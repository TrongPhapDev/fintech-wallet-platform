# Architecture

FintechPay is a React single-page application backed by a Spring Boot REST API monolith.

```mermaid
flowchart LR
    UI["React browser application"] -->|REST and JWT| API["Spring Boot API"]
    API --> DB[("PostgreSQL 16")]
    API -->|JWT blacklist TTL| Redis[("Redis 7")]
    API -->|Create checkout| PayOS["payOS"]
    PayOS -->|Signed webhook| API
```

## Source layout

| Path | Responsibility |
| --- | --- |
| `frontend/src/pages` | Public pages, wallet screens, and admin workspaces |
| `frontend/src/components` | Layout, route guards, forms, dialogs, and shared UI |
| `frontend/src/context` and `frontend/src/services` | Session state, Axios API client, token refresh, and UI feedback |
| `backend/src/main/java/com/fintech/wallet/controller` and `dto` | API routes, request validation, and response types |
| `backend/src/main/java/com/fintech/wallet/service` | Account, wallet, transaction, ledger, savings, loyalty, checkout, and admin logic |
| `backend/src/main/java/com/fintech/wallet/listener` | Post-commit async Spring event listener for loyalty rewards |
| `backend/src/main/java/com/fintech/wallet/repository` and `model` | Data access and JPA entities |
| `backend/src/main/java/com/fintech/wallet/security` | JWT auth filter, token provider, and Redis-backed logout blacklist |
| `backend/src/main/resources/db/migration` | Flyway schema and ledger migrations (`V1`–`V7`) |
| `backend/src/test` and `load-test` | JUnit/Mockito tests and concurrency verification script |

## Account boundaries

Registration creates a `USER`. Staff are provisioned separately and use `/admin`. Spring Security enforces the role split at the API. Customer wallet, savings, loyalty, and payment APIs require `USER`. Staff APIs require `ADMIN`. Both roles can view their own account and change their password. Customers use a six-digit PIN to confirm transfers, withdrawals, and bill payments. The frontend applies a route guard for each workspace.

The browser keeps session tokens in local storage. The API issues short-lived JWT access tokens (15 minutes) and rotates refresh tokens stored in PostgreSQL. On logout, Redis stores the revoked access token with a 15-minute TTL (with an in-memory fallback if Redis is unavailable). Wallet balances are always read directly from PostgreSQL via the unique `user_id` index to guarantee consistency without stale cache risks.

## Money movement

- **Transfer.** The backend verifies the PIN, validates both wallets and currency, locks the two wallet rows in ascending wallet-ID order via PostgreSQL `SELECT ... FOR UPDATE` to prevent deadlocks, and checks the idempotency key. Wallet balance updates, the transaction record, and paired ledger postings are committed atomically.
- **Add money.** Checkout creation uses a two-phase pattern so external payOS HTTP requests never hold a database transaction or wallet lock. A verified matching payOS webhook credits the wallet in a short ACID transaction. Demo mode confirms a checkout owned by the signed-in customer through a separate simulated endpoint.
- **Withdraw and pay bills.** Both acquire a pessimistic row lock on the wallet, debit the balance, and write a paired clearing ledger entry.
- **Savings.** Moving funds between the main wallet and savings pocket locks the main wallet first, then the savings pocket, and writes paired double-entry ledger records (`SAVINGS_DEPOSIT` / `SAVINGS_WITHDRAWAL` against `SAVINGS_POOL_CLEARING`). Demo interest updates run in bounded batches using `FOR UPDATE SKIP LOCKED`.
- **After commit.** A Spring `@TransactionalEventListener(AFTER_COMMIT)` + `@Async` listener awards loyalty points in an independent transaction, using `loyalty_point_ledger(transaction_ref UNIQUE)` to guarantee idempotency.

The **Activity to review** workspace combines backend results with filters, notes, and decisions kept in the browser. [Ledger details and reconciliation](ledger-operations.md)
