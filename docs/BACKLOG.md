# Technical backlog and acceptance criteria

| Story | Current state | Remaining acceptance criteria |
|---|---|---|
| Manage accounts | Demo accounts, balances, positions, transaction history | Account creation workflow; administrative funding controls; broader authorization tests |
| Submit orders | BUY/SELL, LIMIT/MARKET, risk check, reservation, idempotency | Timeout/retry policy tests; durable compensation tracking |
| Match orders | Price-time book, partial fills, bounded per-instrument lanes | Rebuild books after restart; hot-symbol backpressure metrics |
| Settle trades | Idempotent Kafka consumer and local atomic settlement | Retry/DLT policy; stuck-settlement reconciliation and alerting |
| Publish events | Transactional outboxes and processed-event deduplication | Publisher lease/claim strategy for multiple replicas; schema compatibility tests |
| FIX 4.4 simulation | Trading-service acceptor and gateway implementation | Distributed simulator launcher and automated FIX integration tests |
| Web dashboard | Authenticated Angular trading dashboard and WebSocket feed | Component tests, accessibility audit, and browser E2E coverage |
| Operate securely | JWT/RBAC, BCrypt demo login, internal service key, health/metrics/tracing | External identity provider, secret manager, Kafka TLS/SASL, rate limiting |
| End-to-end verification | Module scaffold only | Testcontainers or Compose harness covering gateway → services → Kafka → settlement |
| Measure | JMH source, JFR and SQL scripts | Record dated benchmark and query-plan artifacts on specified hardware |

Additional domain hardening: exchange calendars, fees and tax lots, multi-currency/FX risk, instrument-specific limits, corporate actions, and formal recovery objectives.
