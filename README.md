# FintechPay

FintechPay is a digital wallet project built with React, Spring Boot, PostgreSQL, Redis, and Kafka. It includes a customer wallet and a separate staff console.

Customers can add demo funds, send money to another wallet, review activity, manage savings, and change their account password or transaction PIN. Staff can review platform activity and manage customer access. Transfers, deposits, withdrawals, and demo bill payments record both sides of the movement in a double-entry ledger.

## Run locally

Use the [local setup guide](docs/local-development.md) to run the frontend and backend directly, or to start the local Docker Compose stack.

- Browser app: http://localhost:3000 by default.
- Backend health: http://localhost:8080/actuator/health
- Interactive API reference: http://localhost:8080/swagger-ui.html

Start with a fresh customer account and use demo mode to exercise the wallet without paying through a bank. The [testing guide](docs/testing.md) includes a two-account walkthrough.

## Documentation

| Guide | Contents |
| --- | --- |
| [Local development](docs/local-development.md) | Prerequisites, configuration, demo accounts, and startup |
| [Architecture](docs/architecture.md) | Directory layout, account boundaries, payment flow, and data storage |
| [API reference](docs/api.md) | Routes, permissions, request fields, pagination, and errors |
| [Testing](docs/testing.md) | Automated checks, browser walkthrough, and isolated load tests |
| [Ledger operations](docs/ledger-operations.md) | Clearing accounts, reconciliation, migrations, and measured query plans |

## Demo scope

Deposits use a local simulation in demo mode or the configured payOS integration. Wallet withdrawals record a debit without making an external payout. Bill payments and savings interest are simulated. Admin review filters and notes are stored in the current browser. Use the local setup configuration with disposable data.
