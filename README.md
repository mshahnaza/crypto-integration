# Crypto Payment Charge Service

A service that lets any external system say "charge my client X amount Y". The service:

1. checks that the client exists and has a crypto wallet,
2. requests the client's data (name and status) from a separate client-data service (the "ABC" service
   of the task),
3. checks that the wallet has enough money,
4. transfers the money from the client's wallet to the merchant's wallet,
5. waits for the blockchain confirmation, records every step and answers "Charged successfully"
   (or gives a clear failure code). If the merchant passed a `callbackUrl`, the service calls it when the
   payment is finished.

Stack: Java 21, Spring Boot 3, PostgreSQL, Flyway, Resilience4j, Docker Compose, Caddy, Swagger UI.

## What is real and what is mock

| Part | Implementation | Switch |
|---|---|---|
| Crypto wallet | **Real**: Bitcoin Core 29 (open source) over JSON-RPC, in `regtest` mode (a private blockchain, the coins are worthless). **Mock**: wallets in PostgreSQL, used for development and tests | `WALLET_PROVIDER=bitcoin-regtest` / `mock` |
| Client-data service ("ABC") | **Real separate service**: `client-data-service/`, its own app and container. The payment service calls it over HTTP (`GET /clients/{id}`, header `X-Service-Key`). Its demo data: alice, bob, carol ACTIVE; dave BLOCKED. An in-process **mock** is used only by automated tests | `CLIENT_DATA_PROVIDER=http` / `mock` |
| Merchant + clients | Demo data created on start | `DEMO_ENABLED` |

## Run locally

```bash
docker compose up -d --build
```

- Swagger UI: http://localhost:8080/swagger-ui.html (press **Authorize**, key `demo-key`)
- Demo UI: http://localhost:8080/ui (enter `demo-key`). It uses only the public REST API, so it shows how
  more interfaces can be added on the same use cases.
- Health: http://localhost:8080/actuator/health

| clientId | situation | result |
|---|---|---|
| `alice` | wallet with 1.5 BTC | `SUCCEEDED` |
| `bob` | wallet with 0.0001 BTC | `INSUFFICIENT_FUNDS` |
| `carol` | no wallet | `WALLET_NOT_FOUND` |
| `dave` | BLOCKED in the client-data service | `FAILED` / `CLIENT_REJECTED` |
| anything else | unknown | `CLIENT_NOT_FOUND` |

## Example requests

```bash
# charge alice 0.01 BTC
curl -i -X POST http://localhost:8080/api/v1/payments \
  -H "X-API-Key: demo-key" \
  -H "Idempotency-Key: order-1001" \
  -H "Content-Type: application/json" \
  -d '{"clientId":"alice","amount":0.01,"currency":"BTC","reference":"order-1001"}'
# -> 202 CONFIRMING (money sent, waiting for a block)

# status + full history (SUCCEEDED after the next block, about 10 s)
curl -H "X-API-Key: demo-key" http://localhost:8080/api/v1/payments/<paymentId>

# latest payments
curl -H "X-API-Key: demo-key" "http://localhost:8080/api/v1/payments?limit=10"
```

If you repeat a request with the same `Idempotency-Key`, you get the same payment back
(`Idempotent-Replayed: true`) and nothing is charged again.

## Tests and checks

```bash
mvn verify            # everything below; Docker must be running
mvn spotless:apply    # fix formatting
```

`mvn verify` runs:
- the formatter check (Spotless);
- compilation with warnings treated as errors;
- unit, integration and API tests (Testcontainers starts PostgreSQL and a real Bitcoin Core node);
- the architecture rules (ArchUnit);
- SpotBugs with FindSecBugs;
- the JaCoCo coverage check (at least 80% on domain and application).

The coverage report is in `target/site/jacoco/index.html`.

The client-data service has its own tests: `mvn -f client-data-service/pom.xml verify`.

## Deploy to a VPS (DigitalOcean)

1. Create a Droplet: Ubuntu 24.04, **2 GB RAM** (Basic, about $12/month; the GitHub Student Pack gives
   free credit). Add your SSH key.
2. Connect and install Docker:
   ```bash
   ssh root@<ip>
   curl -fsSL https://get.docker.com | sh
   ```
3. Firewall: allow only SSH, HTTP and HTTPS.
   ```bash
   ufw allow OpenSSH && ufw allow 80/tcp && ufw allow 443/tcp && ufw enable
   ```
4. Get the code and set the secrets:
   ```bash
   git clone <repo-url> app && cd app
   cp .env.example .env && nano .env
   ```
   Replace every `change-me` with a value like the one `openssl rand -hex 24` prints. Set `DOMAIN` to
   your domain. Without a domain, use `<ip-with-dashes>.sslip.io`, e.g. `203-0-113-10.sslip.io`.
5. Start:
   ```bash
   docker compose -f docker-compose.prod.yml up -d --build
   docker compose -f docker-compose.prod.yml ps   # all services "healthy"/"running"
   ```
6. Open `https://<DOMAIN>/swagger-ui.html` and `https://<DOMAIN>/ui`. Caddy gets the HTTPS certificate
   by itself.

Only ports 80 and 443 (Caddy) are open. PostgreSQL, Bitcoin Core, the client-data service and the app can only be reached inside
the Docker network, and `/actuator/*` is hidden from the internet except `/actuator/health`.

**Backup of the database:**
```bash
docker compose -f docker-compose.prod.yml exec -T postgres pg_dump -U cryptopay cryptopay | gzip > backup-$(date +%F).sql.gz
```

**Update:** `git pull && docker compose -f docker-compose.prod.yml up -d --build`.

## CI/CD (GitHub Actions)

- `.github/workflows/ci.yml` runs on every push and pull request:
  - `mvn verify`;
  - gitleaks secret scan over the whole history;
  - Trivy dependency scan;
  - Docker image build and Trivy image scan.
- `.github/workflows/deploy.yml` is an optional deploy that you start by hand (Actions → "Deploy to VPS
  (manual)" → Run workflow). It connects over SSH, runs `git pull` and `docker compose up`, and waits until
  the app is healthy. Add these repository secrets first:
  - `VPS_HOST`;
  - `VPS_USER`;
  - `VPS_SSH_KEY` (private key);
  - optionally `VPS_APP_DIR` (default `app`).

## Configuration

| Variable | Default | Meaning |
|---|---|---|
| `WALLET_PROVIDER` | `bitcoin-regtest` (compose) / `mock` | which wallet adapter is used |
| `DEMO_API_KEY` | `demo-key` (dev only) | API key of the demo merchant |
| `PAYMENT_REQUIRED_CONFIRMATIONS` | `1` | blocks needed for `SUCCEEDED` |
| `CLIENT_DATA_PROVIDER` / `CLIENT_DATA_BASE_URL` | `http` / `http://client-data:8081` | client-data service: real HTTP service or test mock |
| `CLIENT_DATA_API_KEY` | `client-data-dev-key` (dev only) | shared key between the two services |
| `RATE_LIMIT_PER_MINUTE` | `120` | requests per minute per API key (per instance) |
| `CALLBACKS_ALLOW_PRIVATE_NETWORK` | `false` | allow callbacks to private addresses (local testing only) |
