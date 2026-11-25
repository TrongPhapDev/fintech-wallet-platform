# API reference

The local backend serves the API at `http://localhost:8080/api`. Swagger UI is at `/swagger-ui.html` and the OpenAPI document is at `/api-docs`, both relative to the backend origin. Send JSON for request bodies and `Authorization: Bearer <accessToken>` for protected routes.

## Accounts

| Method and path | Access | Purpose |
| --- | --- | --- |
| POST `/api/auth/register` | Public | Register a customer with `fullName`, `email`, `password`, and optional `phone` |
| POST `/api/auth/login` | Public | Authenticate with `email` and `password` |
| POST `/api/auth/refresh` | Public | Exchange a valid `refreshToken` for rotated tokens |
| POST `/api/auth/logout` | Signed in | Revoke the presented access token and the account's refresh tokens |
| GET `/api/auth/me` | Signed in | Read the signed-in account |
| POST `/api/auth/change-password` | Signed in | Change the account password |
| POST `/api/auth/set-transaction-pin` | Customer | Set the initial six-digit `pin` |
| POST `/api/auth/change-transaction-pin` | Customer | Change an existing PIN |

Registration returns `201`. Registration, login, and refresh return the token pair and user details.

## Wallet and activity

These routes require the `USER` role.

| Method and path | Purpose |
| --- | --- |
| POST `/api/wallets` | Create the customer's wallet |
| GET `/api/wallets/me` | Read the customer's own wallet |
| GET `/api/wallets/{walletNumber}` | Look up recipient details |
| GET `/api/wallets/me/performance` | Read monthly wallet activity totals |
| GET `/api/transactions/history` | List the customer's activity. Supports `type` and `search` |
| GET `/api/transactions/{transactionRef}` | Read a transaction belonging to the customer |
| POST `/api/transactions/transfer` | Send funds to `destinationWalletNumber` with an `amount`, `idempotencyKey`, and optional `description` |
| POST `/api/transactions/withdraw` | Debit the wallet for an `amount` with an `idempotencyKey` and optional `description` |
| POST `/api/transactions/pay-bill` | Pay a demo bill with `billType`, `amount`, and `idempotencyKey` |
| POST `/api/transactions/deposit` | Retired direct-deposit route. Returns `410` |
| GET `/api/savings/me` | Read or initialize the customer's savings pocket |
| POST `/api/savings/deposit` | Move an `amount` from the main wallet to savings |
| POST `/api/savings/withdraw` | Move an `amount` from savings to the main wallet |
| GET `/api/loyalty/me` | Read the customer's loyalty balance |

Transfers, withdrawals, and bill payments require the `X-Transaction-PIN` header and return `201` on success. Reuse the same idempotency key and payload when retrying the same operation after an uncertain result. Use a fresh key for a new operation.

Transaction responses return `createdAt` as an ISO 8601 UTC timestamp ending in `Z`. The customer interface displays it in Vietnam time.

## payOS

| Method and path | Access | Purpose |
| --- | --- | --- |
| POST `/api/payos/create-payment` | Customer | Create a pending checkout with `amount` in wallet USD, `returnUrl`, `cancelUrl`, and `idempotencyKey` |
| POST `/api/payos/webhook` | payOS | Receive provider confirmation and verify the signature and checkout details |
| POST `/api/payos/webhook-simulate` | Customer in demo mode | Confirm an owned simulated checkout by `orderCode`. Returns `204` on success |

Checkout creation returns `orderCode`, `checkoutUrl`, `amountVnd`, and `simulated`. A browser redirect displays the return state. The wallet credit is applied by server-side checkout confirmation. See [Ledger operations](ledger-operations.md#reconciliation) for payment reconciliation.

## Staff

These routes require the `ADMIN` role.

| Method and path | Purpose |
| --- | --- |
| GET `/api/admin/stats` | Platform counts and summary statistics |
| GET `/api/admin/users` | List accounts with optional `search`, `role`, and `isActive` filters |
| GET `/api/admin/transactions` | List transactions with optional `type`, `status`, `startDate`, and `endDate` filters |
| GET `/api/admin/suspicious` | List transactions flagged by backend checks |
| POST `/api/admin/users/{userId}/toggle-status` | Toggle account access |
| GET `/api/admin/wallets/{walletNumber}/owner` | Look up a wallet owner's account |

## Pagination and errors

History and staff list endpoints use zero-based `page` and a default `size` of 20. The response includes `content`, `number`, `totalElements`, and `totalPages`.

Errors handled by the API typically return `status`, `error`, `message`, and `path`. Invalid request fields can also include `validationErrors`. Clients should handle auth responses with an empty body.

| Status | Meaning |
| --- | --- |
| `400` | Check inputs, available balance, or the transaction PIN |
| `401` | Sign in again or check login credentials |
| `403` | The current account cannot perform the action |
| `404` | The requested resource or route is unavailable |
| `409` | The request conflicts with existing data |
| `423` | The wallet operation is temporarily busy |
| `429` | Too many requests |
| `500` | The server could not complete the request |
