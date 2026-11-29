# TradeCore — Distributed Trading & Risk Platform

TradeCore is a Java 21/Spring Boot simulation of account funding, pre-trade risk, price-time order matching, asynchronous settlement, Kafka events, and FIX 4.4 order entry. It never connects to an exchange or moves real money.

The current platform consists of an API gateway, trading service, risk service, account/settlement service, Angular dashboard, three PostgreSQL databases, Kafka, and OpenTelemetry/Jaeger. The previous single-process implementation is retained under `legacy-monolith/` as a reference and is not part of the Maven reactor.

## Dashboard

![TradeCore Angular dashboard showing order entry, the simulated ACME market, and portfolio balances](docs/assets/tradecore-dashboard.png)

### Order lifecycle and buyer portfolio

The dashboard exposes filled, cancelled, and active orders alongside the buyer's cash reservation and settled position.

![TradeCore buyer portfolio showing settled positions and the order lifecycle](docs/assets/tradecore-buyer-orders.png)

### Seller proceeds and settlement ledger

Completed trades update the seller's cash and inventory, while the settlement ledger provides the post-trade audit trail.

![TradeCore seller portfolio and settlement ledger showing two settled trades](docs/assets/tradecore-seller-settlement.png)

### Post-trade risk exposure

The risk view aggregates the buyer and seller exposure produced by the executed trades.

![TradeCore live exposure view showing buyer and seller post-trade risk](docs/assets/tradecore-risk-exposure.png)

## Architecture

```text
browser / REST / FIX
          |
    API gateway :8080
          |
  +-------+-------------------+
  |                           |
trading :8081 ---> risk :8082 | synchronous pre-trade decision
  |       \----> accounts :8083 synchronous snapshot/reservation
  |
  +-- transactional outbox --> Kafka --> asynchronous settlement
                                  \----> post-trade exposure
```

Each service owns its schema. Accepted orders reserve cash or inventory before entering an instrument-specific matching lane. A trade and its outbox event commit together in the trading database; the account service consumes that event idempotently and settles it in its own transaction. This is eventual settlement, not a cross-database ACID transaction. See [architecture decisions](docs/ARCHITECTURE.md) and the [backlog](docs/BACKLOG.md).

## Quick start

Prerequisites: Docker Desktop with Compose v2. The full stack needs several gigabytes of free disk for images.

```bash
cp .env.example .env
docker compose up --build
```

Open the dashboard at `http://localhost:4200`. Gateway health is at `http://localhost:8080/actuator/health`; Jaeger is at `http://localhost:16686`. Service Swagger pages are exposed directly at ports 8081, 8082, and 8083.

The demo profile creates users `buyer`, `seller`, and `admin`. The Compose fallback password is `TradeCore-Demo-Only-2026!`; replace it through `.env` for any shared environment.

Stable demo identifiers:

- Buyer account: `aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa`
- Seller account: `bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb`
- ACME instrument: `11111111-1111-1111-1111-111111111111`

```bash
TOKEN=$(curl -s localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"buyer","password":"TradeCore-Demo-Only-2026!"}' | jq -r .token)

curl -s localhost:8080/api/accounts \
  -H "Authorization: Bearer $TOKEN"

curl -s localhost:8080/api/orders \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "accountId":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
    "instrumentId":"11111111-1111-1111-1111-111111111111",
    "side":"BUY",
    "type":"LIMIT",
    "quantity":10,
    "price":101,
    "idempotencyKey":"demo-buy-1"
  }'
```

Submit a seller LIMIT at 100 with the seller token to cross the book. Reusing the same account/idempotency key returns the original order.

## Development and verification

```bash
mvn test
mvn verify
mvn checkstyle:check

cd frontend
npm ci
npm run build
```

The dashboard uses Angular 21 LTS. Use a compatible Node release (Node 22 is used by CI and the container build). The project disables Angular's persistent LMDB cache so builds remain reliable on CI and constrained macOS filesystems.

The `e2e-tests` module is currently a scaffold and does not yet start the distributed stack. Unit tests cover matching, financial invariants, and risk policy. CI runs those tests, JaCoCo reports, the frontend production build, Compose validation, secret scanning, and all service container builds. It does not claim live PostgreSQL/Kafka end-to-end coverage.

Build and run the JMH order-book benchmark:

```bash
mvn -pl trading-service -am -Pjmh -DskipTests package
java -jar trading-service/target/benchmarks.jar -bm thrpt,sample
```

For PostgreSQL profiling, use `sql/generate_dataset.sql`, `sql/reporting.sql`, and `scripts/profile-sql.sh`. Keep raw `EXPLAIN (ANALYZE, BUFFERS)` output when comparing indexes.

## FIX 4.4

Set `FIX_ENABLED=true` before starting the trading service or Compose stack. The acceptor listens on port 9876 and uses [the trading-service acceptor configuration](trading-service/src/main/resources/fix/acceptor.cfg). The legacy simulator and client settings remain under `legacy-monolith/` and `fix/`; a distributed client launcher is still a backlog item.

Configuration comes from [.env.example](.env.example). Never use demo credentials, plaintext Kafka, or fallback secrets outside a local simulation.
