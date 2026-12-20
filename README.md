<p align="center">
  <img src="frontend/public/fintechpay-favicon.png" width="64" height="64" alt="FintechPay logo">
</p>

<h1 align="center">FintechPay</h1>

<p align="center">
  A digital wallet web application built with Spring Boot, PostgreSQL, Redis, and React, featuring double-entry accounting, ACID concurrency control, and payOS checkout integration.
</p>

<p align="center">
  <a href="#quick-start">Quick start</a> ·
  <a href="#features">Features</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#testing">Testing</a> ·
  <a href="#documentation">Documentation</a>
</p>

## Preview

| Customer wallet | Staff console |
| --- | --- |
| ![FintechPay customer dashboard showing a wallet balance, quick actions, and recent activity](docs/screenshots/wallet-overview.jpg) | ![FintechPay staff console showing metrics and recent platform transactions](docs/screenshots/admin-overview.jpg) |

*Screenshots from the application with sample data.*

## Quick start

Clone the repository:

```sh
git clone https://github.com/TrongPhapDev/fintech-wallet-platform.git
cd fintech-wallet-platform
```

**Run directly.** Start PostgreSQL and Redis, configure the backend environment, and start the Spring Boot and Vite processes in separate terminals. [Direct setup for Windows, Linux, and macOS](docs/local-development.md#run-directly)

**Run with Docker Compose.** Create a development `.env` using the setup guide, then run `docker compose up -d --build` from the repository root. [Docker Compose setup](docs/local-development.md#run-with-docker-compose)

| Local service | Address |
| --- | --- |
| FintechPay web app | [localhost:3000](http://localhost:3000) |
| Backend health | [localhost:8080/actuator/health](http://localhost:8080/actuator/health) |
| Swagger UI | [localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html) |
| OpenAPI JSON | [localhost:8080/api-docs](http://localhost:8080/api-docs) |

Vite uses port 3000 by default. Its terminal output shows the actual address.

### Try the demo

1. Register two customer accounts in separate browser profiles, then create a wallet for each in **Overview**.
2. In the sending account, set a transaction PIN under **Account settings → Password and PIN**.
3. Open **Move money → Add money** and confirm a simulated deposit. Send part of the balance to the second wallet.
4. Check both balances and the transfer entry in **Activity**. Use the seeded local staff account to review the same reference in **Money activity**. [Demo account setup](docs/local-development.md#accounts-and-payment-modes)

## Features

| Customer wallet | Staff console |
| --- | --- |
| Create a wallet and send funds to another wallet number. | View platform totals and recent transactions. |
| Add funds through a simulated or configured payOS checkout. | Search accounts and suspend/activate access. |
| Confirm transfers, withdrawals, and bill payments with a 6-digit transaction PIN. | Browse platform transactions with filters and inspect flagged high-value activity. |
| Move funds between main wallet and savings pocket (with paired ledger entries), earn loyalty points, and view activity/receipts. | Review account details and manage the signed-in staff profile. |

> [!NOTE]
> The local demo uses simulated deposits and bill payments. Withdrawals debit the wallet without triggering an external bank payout. Savings interest is simulated for demonstration purposes.

## Architecture

```mermaid
flowchart LR
    Browser["React + Vite"] -->|"REST / JWT"| API["Spring Boot API"]
    API -->|"Wallets, ledger, savings & loyalty"| DB[("PostgreSQL 16")]
    API -->|"JWT logout blacklist (TTL)"| Redis[("Redis 7")]
    API -->|"Create checkout"| PayOS["payOS"]
    PayOS -->|"Signed webhook"| API
```

The backend is a modular Spring Boot (Java 17) monolith using PostgreSQL 16 + Flyway (`V1`–`V7`) as the single source of truth, Redis 7 strictly for short-lived JWT logout revocation (with in-memory fallback), and React 19 + Vite on the frontend.

- **Double-entry accounting.** Transfers, deposits, withdrawals, bill payments, and savings movements write balanced `DEBIT` and `CREDIT` ledger entries in the same PostgreSQL transaction as the balance update, protected by an immutability trigger and reconciliation views.
- **ACID concurrency & idempotency.** Transfers acquire PostgreSQL `SELECT ... FOR UPDATE` row locks in ascending wallet-ID order to prevent deadlocks, combined with JPA `@Version` optimistic locking and unique idempotency keys. External payOS HTTP calls run outside database transactions.
- **Async side effects without extra infrastructure.** After a money transaction commits, Spring `@TransactionalEventListener(AFTER_COMMIT)` + `@Async` awards loyalty points idempotently using a unique `loyalty_point_ledger` constraint.
- **Account boundaries & session security.** Spring Security enforces separate `USER` and `ADMIN` routes, rotates refresh tokens on refresh, revokes active sessions on logout/suspension via Redis TTL blacklist, and validates a 6-digit transaction PIN for money outflows.

```text
backend/       Spring Boot REST API, Flyway migrations (V1-V7), and JUnit tests
frontend/      React customer and staff web application
docs/          Setup, architecture, API, testing, and ledger operations
load-test/     Isolated concurrency and ledger consistency verification script
```

## Testing

| Check | Command and location |
| --- | --- |
| Backend unit tests | In `backend/`, run `mvn test` or `.\mvnw.cmd test` on Windows |
| Frontend lint and build | In `frontend/`, run `npm ci`, `npm run lint`, and `npm run build` |
| Browser walkthrough | Exercise deposits, PIN validation, transfers, and role-based routes. [Walkthrough](docs/testing.md#browser-walkthrough) |
| Ledger concurrency check | Verify concurrent transfers, retries, and PostgreSQL ledger reconciliation. [Test setup](docs/ledger-operations.md#isolated-load-and-query-checks) |

## Documentation

| Guide | Contents |
| --- | --- |
| [Local development](docs/local-development.md) | Requirements, environment variables, startup, and demo accounts |
| [Architecture](docs/architecture.md) | Package layout, account boundaries, and money movement flow |
| [API reference](docs/api.md) | Routes, roles, request fields, pagination, and errors |
| [Testing](docs/testing.md) | Automated checks, browser walkthrough, and concurrency script |
| [Ledger operations](docs/ledger-operations.md) | Clearing accounts, reconciliation views, and query checks |

## Maintainer

[TrongPhapDev](https://github.com/TrongPhapDev) · [letrongphap.work@gmail.com](mailto:letrongphap.work@gmail.com)
