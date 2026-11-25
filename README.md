<p align="center">
  <img src="frontend/public/fintechpay-favicon.png" width="64" height="64" alt="FintechPay logo">
</p>

<h1 align="center">FintechPay</h1>

<p align="center">
  A digital wallet demo with customer and staff workspaces, a double-entry ledger, and an end-to-end payment flow.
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

**Run directly.** Start PostgreSQL, Redis, and Kafka, configure the backend environment, and start the Spring Boot and Vite processes in separate terminals. [Direct setup for Windows, Linux, and macOS](docs/local-development.md#run-directly)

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
| Add funds through a simulated or configured payOS checkout. | Search accounts and manage account access. |
| Confirm transfers, withdrawals, and bill payments with a transaction PIN. | Browse platform transactions and review flagged activity. |
| Move funds into savings, track loyalty points, and view activity, receipts, and notifications. | Review account details and manage the signed-in staff profile. |

> [!NOTE]
> The local demo uses simulated deposits and bill payments. Withdrawals debit the wallet without making an external payout. Savings interest is illustrative, and staff review notes and filters are stored in the browser.

## Architecture

```mermaid
flowchart LR
    Browser["React and Vite"] -->|"REST / JWT"| API["Spring Boot"]
    API -->|"Wallets, transactions, and ledger"| DB[("PostgreSQL")]
    API -->|"Cache, revocation, and locks"| Redis[("Redis")]
    API -->|"Transaction events after commit"| Kafka["Kafka"]
    API -->|"Create checkout"| PayOS["payOS"]
    PayOS -->|"Signed payment confirmation"| API
```

The API is built with Java 17 and Spring Boot, using Flyway for schema migrations. The web app uses React 19, Vite, React Router, and Axios.

- **Ledger consistency.** Transfers, deposits, withdrawals, and demo bill payments write paired ledger entries in the same database transaction as the balance change.
- **Safe retries.** Money movement requests use idempotency keys, and transfers lock wallet rows before updating balances.
- **Account boundaries.** Spring Security enforces separate customer and staff APIs. The browser uses role-specific routes and supports rotating refresh tokens.

```text
backend/       Spring Boot API, Flyway migrations, and backend tests
frontend/      React customer and staff web application
docs/          Setup, architecture, API, testing, and ledger operations
load-test/     k6 workload and isolated ledger concurrency check
prometheus/    Metrics scraping configuration for the local stack
```

## Testing

| Check | Command and location |
| --- | --- |
| Backend tests | In `backend/`, run `mvn test` or `.\mvnw.cmd test` on Windows |
| Frontend lint and build | In `frontend/`, run `npm ci`, `npm run lint`, and `npm run build` |
| Browser walkthrough | Exercise deposits, PIN validation, transfers, and role-based routes. [Walkthrough](docs/testing.md#browser-walkthrough) |
| Ledger and load checks | Compare API balances with Redis and PostgreSQL postings on an isolated demo instance. [Test setup and recorded results](docs/ledger-operations.md#isolated-load-and-query-checks) |

## Documentation

| Guide | Contents |
| --- | --- |
| [Local development](docs/local-development.md) | Requirements, environment variables, startup, and demo accounts |
| [Architecture](docs/architecture.md) | Package layout, account boundaries, and payment flow |
| [API reference](docs/api.md) | Routes, roles, request fields, pagination, and errors |
| [Testing](docs/testing.md) | Automated checks, browser walkthrough, and load tests |
| [Ledger operations](docs/ledger-operations.md) | Clearing accounts, reconciliation, migration, and query profiling |

## Maintainer

[TrongPhapDev](https://github.com/TrongPhapDev) · [letrongphap.work@gmail.com](mailto:letrongphap.work@gmail.com)
