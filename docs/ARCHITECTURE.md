# Architecture decisions

## ADR-001 — Service decomposition

TradeCore 2 is a distributed platform with four core Spring Boot applications and one optional application:

- API gateway: authentication, JWT issuance, authorization, and HTTP/WebSocket routing.
- Trading service: instruments, order lifecycle, idempotency, matching, trades, FIX, and execution events.
- Risk service: pre-trade limits and post-trade exposure projections.
- Account/settlement service: accounts, balances, positions, reservations, settlement, and transaction history.
- AI assistant service (optional): local model orchestration, read-only tool calling, documentation retrieval, and explanations grounded in authorized service data.

Each stateful service owns a PostgreSQL database. `tradecore-common` contains transport contracts, event records, shared enums, and JWT handling; it contains no persistence model. The Angular frontend talks only to the gateway.

The former modular monolith is preserved under `legacy-monolith/` for comparison. It is not built by the root reactor.

## ADR-007 — The AI assistant is optional and read-only

The assistant uses Spring AI with a local Ollama model. It has no datasource and receives no Kafka events. Its fixed tool allowlist calls existing HTTP APIs, so data ownership remains with the core services and the core platform remains operational without the assistant or model.

Every account-scoped tool verifies ownership from the caller's JWT-visible accounts. Risk tools additionally enforce risk/admin roles. Deterministic Java code performs financial correlation with `BigDecimal`; the model explains results but does not calculate authoritative balances. State-changing tools, generic SQL, and arbitrary network access are intentionally absent. Optional in-memory RAG indexes packaged Markdown documentation only.

## ADR-002 — Order admission is a compensating workflow

Order submission is idempotent on `(account_id, idempotency_key)`. The trading service first persists the order, then synchronously obtains an account snapshot, requests a risk decision, and reserves cash or inventory. Only a successfully reserved order is accepted and enqueued for matching.

These calls cannot form one database transaction. If admission fails, the order is rejected. If a reservation succeeded but final acceptance fails, the service first attempts synchronous release and falls back to an outbox-backed `ReservationReleaseRequested` command. Reconciliation and timeout handling remain required production hardening.

## ADR-003 — Deterministic matching

Each instrument has a serial lane over a bounded executor. Different instruments can match concurrently while one instrument preserves deterministic price-time decisions. The in-memory book uses a short lock, and execution reloads both orders with pessimistic locks in lexical UUID order before applying fills.

The database is the source of truth for order state. The in-memory book is an accelerator and currently lacks durable recovery snapshots; restart recovery is a backlog item.

## ADR-004 — Eventual, idempotent settlement

A trade, order fills, and a `TradeExecuted` outbox row commit atomically in the trading database. Kafka publication can redeliver. The account service therefore stores processed event IDs and enforces one settlement per trade before changing reservations, cash, positions, and transaction history in a local transaction.

Settlement is eventually consistent across services. There is deliberately no distributed transaction spanning trading and accounts. Operational reconciliation must detect events that exhaust retries or remain unsettled.

## ADR-005 — Transactional outbox

Trading, risk, and account services write business state and outbox rows in the same local transaction. Scheduled publishers send versioned topics and mark rows published only after Kafka acknowledges them. A crash between send and mark may duplicate an event; consumers must remain idempotent.

## ADR-006 — Money and market orders

Financial amounts use `BigDecimal`, scale 4, and `HALF_EVEN`. A MARKET request needs an indicative price for reservation and limit checks, but that value is not a matching limit. Two market orders cannot establish a deterministic execution price.

## Security boundary

The gateway validates user JWTs and applies public route authorization. Downstream services also validate JWTs. Internal endpoints require the configured service key. Demo defaults, plaintext Kafka, and permissive local networking are development-only.

## Lock order

Within a service transaction, entities are locked by lexical UUID. Trade execution locks orders in UUID order. Settlement locks reservations, then accounts in UUID order, then positions. Cross-service calls are never made while relying on a remote database lock.
