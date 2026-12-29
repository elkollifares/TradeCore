# TradeCore — Distributed Trading & Risk Platform

[![CI](https://github.com/elkollifares/TradeCore/actions/workflows/ci.yml/badge.svg?branch=master)](https://github.com/elkollifares/TradeCore/actions/workflows/ci.yml)

TradeCore is a Java 21/Spring Boot simulation of account funding, pre-trade risk, price-time order matching, asynchronous settlement, Kafka events, and FIX 4.4 order entry. It never connects to an exchange or moves real money.

The current platform consists of an API gateway, trading service, risk service, account/settlement service, an optional local AI assistant, Angular dashboard, three PostgreSQL databases, Kafka, and OpenTelemetry/Jaeger. The previous single-process implementation is retained under `legacy-monolith/` as a reference and is not part of the Maven reactor.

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
  +-------+----------------------+-------------------------+
  |                              |                         |
trading :8081 ---> risk :8082    |                 AI assistant :8084
  |       \----> accounts :8083  |                    | read-only tools
  |                              |                    +--> service APIs
  +-- transactional outbox --> Kafka --> settlement  +--> Ollama (local)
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

## Local AI assistant (optional)

**Generative AI Assistant powered by Spring AI, secure Tool Calling, and local LLM inference via Ollama.** It can explain authorized accounts, positions, orders, trades, settlements, risk exposure, and reconciliation results. Tools call existing service APIs and never connect directly to a database. The model cannot submit/cancel orders, reserve/release funds, settle trades, or run arbitrary SQL.

### Grounded assistant demonstrations

Suggested questions provide quick explanations grounded in the authenticated user's live TradeCore data. The assistant presents readable references such as `DEMO-BUY-001` and `ACME` while retaining order and trade IDs when they are useful for traceability.

![TradeCore AI Assistant answering suggested portfolio and cash-reservation questions with live account and instrument data](docs/assets/tradecore-ai-suggested-questions.png)

The assistant also accepts personalized, free-form questions through **Spring AI, Ollama, and Secure Tool Calling**. This example asks for the portfolio's acquisition cost and average purchase price, then requests the IDs of successfully settled purchase trades.

![TradeCore AI Assistant answering personalized questions about acquisition cost, average price, and settled trade IDs](docs/assets/tradecore-ai-custom-questions.png)

The core trading stack does not depend on Ollama. If the model is stopped, all non-AI features remain available and assistant requests return a clean `503` response.

### macOS with native Ollama

Install Ollama, then pull the default model (about 2.5 GB):

```bash
ollama pull qwen3:4b
ollama serve # omit this if the Ollama app is already running

cp .env.example .env
docker compose up -d --build
docker compose --profile ai up -d --build ai-assistant-service api-gateway frontend
```

The AI service uses `http://host.docker.internal:11434` by default. Qwen3 4B is the recommended/default model; allow roughly 4–6 GB of free memory for the model and runtime in addition to the TradeCore stack. On a constrained machine, pull `qwen3:1.7b` or `qwen3:0.6b` and set `OLLAMA_MODEL` to that tag. Free-form questions always continue through **Spring AI, Ollama, and Secure Tool Calling** regardless of the configured model.

### Linux or fully containerized Ollama

```bash
cp .env.example .env
docker compose up -d --build
docker compose --profile ollama up -d ollama
docker compose exec ollama ollama pull qwen3:4b
OLLAMA_BASE_URL=http://ollama:11434 \
  docker compose --profile ai --profile ollama up -d --build ai-assistant-service api-gateway frontend
```

To enable documentation retrieval, also run `docker compose exec ollama ollama pull nomic-embed-text` and set `AI_RAG_ENABLED=true`. RAG is off by default, is kept in memory, and only indexes the repository README and Markdown architecture documents packaged with the service.

Useful endpoints:

- `POST /api/ai/chat` — authenticated chat request: `{"message":"Why is my cash reserved?"}`
- `GET /api/ai/status` — configured model, RAG state, and read-only guarantee
- `GET :8084/actuator/health` — service health; model availability is intentionally reported by chat requests, not by core stack health

Example questions:

- “Explain my portfolio.”
- “Why is my cash reserved?”
- “Analyze my rejected orders.”
- “Summarize today’s trades.”
- “Is trade settlement complete?”
- “Check my account consistency.”

Security controls include normal JWT validation, ownership checks before every account-scoped tool, role checks for risk data, per-user rate limiting, input length/injection screening, model timeouts, output secret redaction, and logs that contain request metadata rather than prompts or financial answers. Live financial facts must come from tools; `BigDecimal` service results remain authoritative. See the detailed [AI assistant design and operations guide](docs/AI_ASSISTANT.md).

Current limitations: chat history is browser-local and cleared on refresh, responses are not streamed, small local models can be slow or imprecise, RAG is optional rather than a durable vector store, and the assistant is deliberately read-only.

## Order replay QA with Jira and Confluence

If a buyer retries an order after a timeout, the platform should return the original order ID and reserve cash only once. [tradecore_atlassian.py](tradecore_atlassian.py) turns this risk into a Jira task and a Confluence test plan for a sprint.

```mermaid
flowchart TD
    A[Submit a limit buy] --> B[Replay with the same account and key]
    B --> C{Same ID and one reservation?}
    C -->|Yes| D[Match a sell order and reconcile both accounts]
    C -->|No| E[Record a defect in Jira]
    D --> F{One settlement per side?}
    F -->|No| E
    F -->|Yes| G[Attach release evidence]
```

| QA responsibility | Evidence to collect |
| --- | --- |
| Sprint planning | Assign an owner and reviewer to the Jira task. Link the Confluence page and agree on the expected balances. |
| Defect triage | Record the build, trace ID, replay steps and balance difference. Treat a duplicate debit as a release blocker. |
| Post-deployment checks | Check `/actuator/health` on the gateway, repeat the scenario with synthetic accounts and compare the ledger with the expected balances. |
| Regression testing | Repeat the failing steps on the corrected build and attach the before-and-after results to Jira. |

### Publish the QA plan

From the repository root, preview both request bodies with `python3 tradecore_atlassian.py`. For a test site, set `ATLASSIAN_SITE` (such as `https://team.atlassian.net`), `JIRA_PROJECT` (project key), `CONFLUENCE_SPACE_ID` (numeric), `ATLASSIAN_EMAIL` and `ATLASSIAN_API_TOKEN` in your local environment.

Run `python3 tradecore_atlassian.py --publish` once. The script creates a Jira **Task** first, then a Confluence Cloud page. If the second request fails, check for the existing task before retrying to avoid duplicates.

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

The `e2e-tests` module is currently a scaffold and does not yet start the distributed stack. Unit tests cover matching, financial invariants, risk policy, AI authorization/tool restrictions, prompt safety, timeouts, and reconciliation. CI runs those tests, JaCoCo reports, the frontend production build, Compose validation, dependency review, secret scanning, and all service container builds. Ollama/model downloads are deliberately excluded from CI. It does not claim live PostgreSQL/Kafka/model end-to-end coverage.

Build and run the JMH order-book benchmark:

```bash
mvn -pl trading-service -am -Pjmh -DskipTests package
java -jar trading-service/target/benchmarks.jar -bm thrpt,sample
```

For PostgreSQL profiling, use `sql/generate_dataset.sql`, `sql/reporting.sql`, and `scripts/profile-sql.sh`. Keep raw `EXPLAIN (ANALYZE, BUFFERS)` output when comparing indexes.

## FIX 4.4

Set `FIX_ENABLED=true` before starting the trading service or Compose stack. The acceptor listens on port 9876 and uses [the trading-service acceptor configuration](trading-service/src/main/resources/fix/acceptor.cfg). The legacy simulator and client settings remain under `legacy-monolith/` and `fix/`; a distributed client launcher is still a backlog item.

Configuration comes from [.env.example](.env.example). Never use demo credentials, plaintext Kafka, or fallback secrets outside a local simulation.
