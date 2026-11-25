# Architecture

FintechPay is a React single-page application backed by a Spring Boot REST API.

```mermaid
flowchart LR
    UI["React browser application"] -->|REST and JWT| API["Spring Boot API"]
    API --> DB[("PostgreSQL")]
    API --> Redis[("Redis")]
    API -->|After commit| Kafka["Kafka"]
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
| `backend/src/main/java/com/fintech/wallet/service` | Account, wallet, transaction, ledger, checkout, and admin logic |
| `backend/src/main/java/com/fintech/wallet/repository` and `model` | Data access and JPA entities |
| `backend/src/main/java/com/fintech/wallet/security` and `lock` | Authentication and Redis-backed locks |
| `backend/src/main/resources/db/migration` | Flyway schema and ledger migrations |
| `backend/src/test` and `load-test` | Unit and targeted integration checks, load scripts |

## Account boundaries

Registration creates a `USER`. Staff are provisioned separately and use `/admin`. Spring Security enforces the role split at the API. Customer wallet, savings, loyalty, and payment APIs require `USER`. Staff APIs require `ADMIN`. Both roles can view their own account and change their password. Customers use a six-digit PIN to confirm transfers, withdrawals, and bill payments. The frontend applies a route guard for each workspace.

The browser keeps session tokens in local storage. The API issues short-lived JWT access tokens and rotates refresh tokens. Redis supports token revocation, wallet balance caching, and distributed locks. PostgreSQL stores users, refresh token records, wallets, transactions, ledger entries, savings, and loyalty data.

## Money movement

- **Transfer.** The backend verifies the PIN, validates the wallets and amount, and uses an idempotency key and database row locks. Wallet balance changes, the transaction record, and paired ledger postings are committed together.
- **Add money.** The backend creates a pending checkout and records the expected VND amount using the app's fixed USD-to-VND conversion. A verified matching payOS callback credits the wallet. Demo mode confirms a checkout owned by the signed-in customer through a separate simulated endpoint.
- **Withdraw and pay bills.** Both debit the wallet and write a clearing entry. Withdrawal captures the internal debit. Demo bill payment updates app records.
- **Savings.** Funds move between the main wallet and a savings pocket. This uses separate balance records. The interest shown in the UI is simulated.
- **After commit.** With Kafka enabled, an application listener publishes transaction events after the database commits, and the consumer awards loyalty points. With `APP_KAFKA_ENABLED=false`, the application listener awards the points directly in a separate transaction. Neither path currently uses a transactional outbox.

The **Activity to review** workspace combines backend results with filters, notes, and decisions kept in the browser. [Ledger details and rehearsal results](ledger-operations.md)
