# Crypto Payment Charge Service

A service that lets any external system say "charge my client X amount Y". The service:

1. checks that the client exists and has a crypto wallet,
2. requests the client's data from the client-data service ("ABC"),
3. checks that the wallet has enough money,
4. transfers the money from the client's wallet to the merchant's wallet,
5. records every step and answers "Charged successfully" (or a clear failure code).

The wallet is **Bitcoin Core** (open source), running as a private local blockchain (`regtest`).

Stack: Java 21, Spring Boot 3, PostgreSQL, Flyway, Docker Compose, Swagger UI.

## Run

```bash
docker compose up -d --build
```

- Swagger UI: http://localhost:8080/swagger-ui.html (press **Authorize**, key `demo-key`)
- Health: http://localhost:8080/actuator/health

On the first start the `regtest-miner` container creates the demo wallets and funds them. After that it
mines a block every 10 seconds, which confirms the payments.

| clientId | situation | result |
|---|---|---|
| `alice` | wallet with 1.5 BTC | `SUCCEEDED` |
| `bob` | wallet with 0.0001 BTC | `INSUFFICIENT_FUNDS` |
| `carol` | no wallet | `WALLET_NOT_FOUND` |
| `dave` | blocked in ABC | `FAILED` / `CLIENT_REJECTED` |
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

# a few seconds later: status and full history
curl -H "X-API-Key: demo-key" http://localhost:8080/api/v1/payments/<paymentId>
# -> "status": "SUCCEEDED", "message": "Charged successfully"
```

If you send the same request again with the same `Idempotency-Key`, you get the same payment back. The
money is not charged a second time.

## Tests

```bash
mvn verify
```

Docker must be running: the tests start PostgreSQL and a real Bitcoin Core node in containers.

## Deploy to a VPS (e.g. DigitalOcean)

1. Create a droplet with Ubuntu 24.04 (1 GB RAM is enough) and connect: `ssh root@<ip>`.
2. Install Docker: `curl -fsSL https://get.docker.com | sh`.
3. Get the code: `git clone <repo-url> app && cd app`.
4. Set the secrets: `cp .env.example .env` and change all `change-me` values.
5. Start: `docker compose up -d --build`.
6. Open the firewall:
   ```bash
   ufw allow OpenSSH && ufw allow 8080/tcp && ufw enable
   ```
7. Open `http://<ip>:8080/swagger-ui.html`.

Only port 8080 is published. PostgreSQL and Bitcoin Core can be reached only inside the Docker network.

## Configuration

| Variable | Default | Meaning |
|---|---|---|
| `WALLET_PROVIDER` | `bitcoin-regtest` (compose) / `mock` | which wallet adapter is used |
| `DEMO_API_KEY` | `demo-key` | API key of the demo merchant |
| `PAYMENT_REQUIRED_CONFIRMATIONS` | `1` | blocks needed for `SUCCEEDED` |
| `ABC_PROVIDER` / `ABC_BASE_URL` | `mock` | client-data service: built-in mock or real HTTP service |
