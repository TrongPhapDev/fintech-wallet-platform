# Local development

## Run directly

Use Java 17, Node.js 20 or later with npm, PostgreSQL 16, and Redis 7. On Windows, the repository includes a Maven wrapper. Set `JAVA_HOME` to your JDK 17 directory if Java 17 is not default on `PATH`. On Linux or macOS, use an installed Maven 3.9.x. Start PostgreSQL (port 5432) and Redis (port 6379) first.

Create a development database and role in PostgreSQL. Substitute a local password and set the same value in the backend shell. Flyway applies all schema migrations (`V1`–`V7`) automatically when the backend starts.

```sql
CREATE ROLE wallet_user LOGIN PASSWORD 'replace-with-local-password';
CREATE DATABASE fintech_wallet OWNER wallet_user;
```

Open a PowerShell terminal at the repository root and run:

```powershell
$jwtKey = New-Object byte[] 48
$jwtRng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try { $jwtRng.GetBytes($jwtKey) } finally { $jwtRng.Dispose() }
$env:JWT_SECRET = [Convert]::ToBase64String($jwtKey)
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:5432/fintech_wallet'
$env:SPRING_DATASOURCE_USERNAME = 'wallet_user'
$env:SPRING_DATASOURCE_PASSWORD = 'replace-with-local-password'
$env:APP_DEMO_ENABLED = 'true'
$env:PAYOS_CLIENT_ID = 'mock'
$env:PAYOS_API_KEY = 'mock'
$env:PAYOS_CHECKSUM_KEY = 'mock'
Set-Location backend
.\mvnw.cmd spring-boot:run
```

On Linux or macOS, export the same settings in your shell and run `mvn spring-boot:run` from `backend/`.

Open a second terminal at the repository root:

```sh
cd frontend
npm ci
npm run dev
```

Vite defaults to port 3000 and proxies `/api` to `127.0.0.1:8080`. The backend should return `{"status":"UP"}` from `/actuator/health`.

## Run with Docker Compose

From the repository root, put these values in a local `.env` file:

```dotenv
JWT_SECRET=replace-with-your-generated-key
DB_PASSWORD=replace-with-a-local-database-password
APP_DEMO_ENABLED=true
PAYOS_CLIENT_ID=mock
PAYOS_API_KEY=mock
PAYOS_CHECKSUM_KEY=mock
```

```sh
docker compose up -d --build
docker compose ps
docker compose logs -f backend
```

Docker Compose starts 4 services: `postgres`, `redis`, `backend` (port 8080), and `frontend` (port 3000). `docker compose down` stops the stack and preserves named volumes.

## Accounts and payment modes

- Create customer accounts on `/register`. They start with an empty wallet balance after wallet creation.
- A fresh database in demo mode seeds `admin@fintech.com` with password `admin123` when no overrides are configured. Sign in through `/login` to reach `/admin`.
- Outside demo mode, supply `APP_ADMIN_EMAIL` and an `APP_ADMIN_PASSWORD` of at least 12 characters to provision an initial staff account.
- For a configured payOS environment, set the three provider credentials and `APP_DEMO_ENABLED=false`. Register `/api/payos/webhook` with payOS. [API details](api.md#payos)
- If the frontend and API use separate origins, set `VITE_API_URL` when building the frontend and add the exact frontend origin to `APP_SECURITY_ALLOWED_ORIGINS`.
