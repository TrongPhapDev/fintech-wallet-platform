# Local development

## Run directly

Use Java 17 or later, Node.js 20 or later with npm, PostgreSQL 16, Redis, and Kafka. On Windows, the repository includes a Maven wrapper. Set `JAVA_HOME` to your JDK directory if Java is unavailable on `PATH`. On Linux or macOS, use an installed Maven 3.9.x. Start your local infrastructure first. The backend defaults to PostgreSQL on port 5432, Redis on 6379, and Kafka on 9092.

Create a development database and role in PostgreSQL. Substitute a local password and set the same value in the backend shell. Flyway creates the tables when the backend starts.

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

On Linux or macOS, export the same settings in your shell and run `mvn spring-boot:run` from `backend/`. Save your environment's signing key in local secret storage if you want sessions to survive backend restarts. Spring Boot reads shell environment variables in this workflow. Compose's root `.env` is a separate configuration source.

Open a second terminal at the repository root:

```sh
cd frontend
npm ci
npm run dev
```

Vite prints the browser address. It defaults to port 3000 and proxies `/api` to `127.0.0.1:8080`. To use port 5173 explicitly, run `npm run dev -- --port 5173`. The backend should return `{"status":"UP"}` from `/actuator/health`.

## Run with Docker Compose

From the repository root, put these values in a local `.env` file. Generate a signing key as shown above and substitute the placeholders before starting.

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

The frontend is available on port 3000 and the API on port 8080. Compose also starts PostgreSQL, Redis, Kafka, Prometheus, and Grafana. Use this stack locally. Its settings include a low bcrypt work factor, disabled application rate limiting, and a development Grafana password. `docker compose down` stops the stack and preserves its named volumes.

For a standalone backend environment with PostgreSQL and Redis, set `APP_KAFKA_ENABLED=false` to skip Kafka. The backend awards loyalty points after the wallet transaction commits. The default local configuration continues to publish transaction events through Kafka.

## Accounts and payment modes

- Create customer accounts on `/register`. They start with an empty wallet balance after wallet creation.
- A fresh database in demo mode seeds `admin@fintech.com` with password `admin123` when no overrides are configured. Sign in through `/login` to reach `/admin`. Seed settings leave existing passwords intact.
- Outside demo mode, supply `APP_ADMIN_EMAIL` and an `APP_ADMIN_PASSWORD` of at least 12 characters to provision an initial staff account. Use a fresh database or rotate any previously seeded local credentials before exposing an environment.
- For a configured payOS environment, set the three provider credentials and `APP_DEMO_ENABLED=false`. Register the backend's `/api/payos/webhook` with the provider. [API details](api.md#payos)
- If the frontend and API use separate origins, set `VITE_API_URL` when building the frontend and add the exact frontend origin to the backend's comma-separated `APP_SECURITY_ALLOWED_ORIGINS`. Keep keys and unpublished credentials outside Git.

If the UI opens but requests fail, check backend health, the frontend proxy or API URL, and the backend log for PostgreSQL, Redis, or Kafka connection errors. If a port is busy, check which instance owns it before starting a second stack.
