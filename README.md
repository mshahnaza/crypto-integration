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

Stack: Java 21, Spring Boot 3, Spring Data JPA, Lombok, MapStruct, PostgreSQL, Flyway, Resilience4j,
Docker Compose, Caddy, Swagger UI.

Code layout (layered): `controller` -> `service` (interfaces) / `service/impl` -> `db/repository`, and
`provider` for external systems (wallet, client-data service, callbacks), each behind an interface.
Other packages: `dto`, `mapper`, `db/entity`, `db/enums`, `exception`, `config`, `security`, `scheduler`.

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
- Wallet: http://localhost:8080/wallet (enter `demo-key` and choose a client). What a client sees: balance, payment,
  live status and history. The sign-in is for the demo only: it has no password and the store key is typed in the
  browser.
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

Every answer has the same envelope: `{"success": true|false, "message": "...", "result": {...}, "time": "..."}`.
On success `message` is a human text; on failure it is a stable code (e.g. `INSUFFICIENT_FUNDS`).

```bash
# charge alice 0.01 BTC
curl -i -X POST http://localhost:8080/api/v1/payments   -H "X-API-Key: demo-key"   -H "Idempotency-Key: order-1001"   -H "Content-Type: application/json"   -d '{"clientId":"alice","amount":0.01,"currency":"BTC","reference":"order-1001"}'
# -> 202, result.status = CONFIRMING (money sent, waiting for a block)

# one payment with its full status history (SUCCEEDED after the next block, about 10 s)
curl -H "X-API-Key: demo-key" http://localhost:8080/api/v1/payments/<id>

# wallet balance of a client
curl -H "X-API-Key: demo-key" http://localhost:8080/api/v1/clients/alice/balance

# search payments (newest first, paged)
curl -X POST http://localhost:8080/api/v1/payments/filter   -H "X-API-Key: demo-key" -H "Content-Type: application/json"   -d '{"clientId":"alice","statuses":["SUCCEEDED"],"page":1,"size":20}'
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
- the architecture rules (ArchUnit: controller -> service -> repository/provider, no field injection);
- SpotBugs with FindSecBugs;
- the JaCoCo coverage check (at least 80% on the service layer).

The coverage report is in `target/site/jacoco/index.html`.

The client-data service has its own tests: `mvn -f client-data-service/pom.xml verify`.

### Browser tests (Selenium)

`e2e-tests/` opens Chrome, uses the wallet and the demo UI like a person and checks the order of the payment steps.
Start the system with `docker compose up -d --build` first. Chrome must be installed; Selenium finds the driver.

```bash
mvn -f e2e-tests/pom.xml test
```

| Option | Meaning |
|---|---|
| `-DbaseUrl=http://localhost:8088` | address of the running system (default port 8080) |
| `-DapiKey=...` | store key (default `demo-key`) |
| `-Dslow=1000` | pause after every action, in milliseconds, to show the tests to people |
| `-Dheadless=true` | no visible browser window |
| `-Dtest=WalletFlowTest#successfulPayment` | run one test |

If a test fails, its screenshot is in `e2e-tests/target/screenshots`.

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

If an older version (before the layered rewrite) was already started on this machine, its database schema
is different: remove the old data once with `docker compose down -v` before starting.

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
