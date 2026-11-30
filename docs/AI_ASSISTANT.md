# AI assistant design and operations

## Scope

`ai-assistant-service` is an optional Java 21/Spring Boot service on port 8084. Spring AI connects it to an Ollama-hosted Qwen3 model. The service answers explanatory questions by invoking a fixed allowlist of read-only Java tools; it does not expose a generic HTTP client, database connection, shell, or SQL tool to the model.

The assistant is advisory. Account balances, reservations, positions, orders, trades, and settlements returned by their owning services are the source of truth. The model is instructed to distinguish a `FILLED` order from a `SETTLED` trade and must not invent missing values.

## Request flow

```text
Angular AI tab
  -> API Gateway (JWT preserved)
    -> AI Assistant
      -> prompt guard + per-user rate limit
      -> optional documentation retrieval
      -> suggested data question: deterministic explanation from authorized REST APIs
      -> free-form question: Qwen3 through Ollama
        -> allowlisted Spring AI tool calls
          -> Trading / Account / Risk REST APIs
      -> output secret redaction
```

The six suggested dashboard questions use deterministic formatting of current authorized API data. This keeps those common diagnostics fast and available on low-memory machines. They are not mock or hard-coded financial answers. Every other question continues through Spring AI, Ollama, and the read-only tool-calling allowlist, preserving the generative assistant behavior.

Account-scoped tools first load `/api/accounts` with the caller's JWT and reject identifiers the caller does not own. Internal reconciliation and reservation endpoints are called only after that ownership check and require the same internal service key used by other trusted services. Risk exposure requires `ROLE_ADMIN` or `ROLE_RISK_MANAGER`.

Tool results retain UUIDs for service calls and audit traceability, but also resolve accounts through the read-only `/api/accounts/references` directory and instruments through `/api/instruments`. User-facing explanations therefore prefer account references such as `DEMO-BUY-001` and symbols such as `ACME`. Ordinary traders receive only their own account references; `ADMIN` and `RISK_MANAGER` can resolve the accounts present in authorized risk exposure.

## Read-only tool allowlist

- account balance and portfolio positions
- order history and individual order details
- settlement history and status
- risk exposure (role restricted)
- instrument details
- trading summary
- settled portfolio acquisition cost and trade provenance
- deterministic account consistency/reconciliation

Reconciliation correlates service-owned API responses. It identifies open orders without reservations, terminal or fully settled orders with live reservations, cash/share mismatches, and executed trades without successful settlement. Monetary calculations use `BigDecimal`; the language model only explains the deterministic result.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `OLLAMA_BASE_URL` | `http://host.docker.internal:11434` in Compose | Ollama endpoint |
| `OLLAMA_MODEL` | `qwen3:4b` | Local chat/tool model |
| `AI_REQUEST_TIMEOUT` | `75s` | End-to-end generation deadline (below the Nginx deadline) |
| `AI_GROUNDED_REQUEST_TIMEOUT` | `20s` | Model budget before using an already-fetched live-data answer |
| `AI_RETRY_MAX_ATTEMPTS` | `1` | Avoid retry storms after Ollama process or memory failures |
| `AI_REQUESTS_PER_MINUTE` | `12` | Per-authenticated-user rate limit |
| `AI_RAG_ENABLED` | `false` | Enable local documentation retrieval |
| `OLLAMA_EMBEDDING_MODEL` | `nomic-embed-text` | Optional embedding model |
| `AI_SERVICE_MEMORY_LIMIT` | `768m` | Assistant container limit (model is separate) |
| `OLLAMA_MEMORY_LIMIT` | `6g` | Optional Ollama container limit |

The model context is capped at 4096 tokens and output at 128 tokens. Ollama is configured for one loaded model and one parallel request in the provided Compose profile to avoid memory pressure.

`qwen3:4b` remains the recommended/default model when enough memory is available. A constrained machine can opt into `qwen3:0.6b` without changing application code:

```bash
docker compose exec ollama ollama pull qwen3:0.6b
# set OLLAMA_MODEL=qwen3:0.6b in .env, then recreate only the AI service
docker compose --profile ai --profile ollama up -d --no-deps --force-recreate ai-assistant-service
```

To return to the higher-quality model, pull `qwen3:4b`, set `OLLAMA_MODEL=qwen3:4b`, and recreate the AI service with the same command.

## Security and failure behavior

- `/api/ai/**` requires a valid TradeCore JWT; actuator health and API documentation remain public.
- Authorization is enforced in tool code as well as downstream services.
- Prompt patterns requesting system prompts, secrets, scripts/SQL, or state changes are rejected before inference.
- User prompts and financial response bodies are not written to application logs.
- JWT-shaped output is redacted as a final defense.
- Model/tool timeouts become generic `503` responses; rate limits become `429` responses.
- If a custom portfolio, acquisition, cash, order, trade, settlement, or consistency question already has an authoritative live-data result, the model still gets a bounded chance to explain it; a timeout returns that deterministic authorized-data explanation instead of a gateway error.
- Disabling or stopping the AI service does not alter order entry, matching, Kafka, settlement, or risk processing.

Prompt-injection filtering reduces risk but cannot make a language model a security boundary. The hard boundary is the restricted tool set, ownership/RBAC checks, downstream authorization, and absence of mutation/database tools.

## Verification

```bash
mvn -pl ai-assistant-service -am test
cd frontend && npm ci && npm run build
docker compose config --quiet
```

The automated suite mocks model inference and downstream REST responses, so CI needs no GPU, API key, Ollama server, or model download. It covers JWT access, ownership and role checks, tool annotations/read-only behavior, prompt injection, unavailable/timeout handling, secret redaction, and deterministic financial reconciliation.

After pulling the configured model and starting Ollama, the opt-in local smoke test is:

```bash
OLLAMA_INTEGRATION_TEST=true OLLAMA_BASE_URL=http://localhost:11434 \
  mvn -pl ai-assistant-service -Dtest=OllamaSmokeIntegrationTest test
```
