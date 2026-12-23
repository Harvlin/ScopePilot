# ScopePilot Backend

Spring Boot 4 (Java 21) backend for **ScopePilot** — an agentic contract and WhatsApp conversation auditor that protects freelancer revenue with evidence-backed findings, deterministic impact math, and payload-bound T2 approval gates.

> **Disclaimer:** All synthetic demo outputs, findings, actions, and change-order PDFs carry the notice: **"Estimate only, not legal advice."**

---

## Environment Variables

| Variable | Default | Description |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | _(none / `prod` in Docker)_ | Use `prod` for validation-only schema mode; `local` enables local overrides. |
| `SPRING_JPA_DDL_AUTO` | `validate` (`update` in `local`) | Hibernate DDL mode. `prod` enforces `validate` or `none` via `DdlAutoGuard`; Flyway owns migrations. |
| `MYSQL_HOST` | `localhost` (`mysql` in Compose) | MySQL 8+ hostname. |
| `MYSQL_PORT` | `3306` | MySQL port. |
| `MYSQL_DATABASE` | `scopepilot` | Database name. |
| `MYSQL_USER` | `scopepilot` | Database username. |
| `MYSQL_PASSWORD` | `scopepilot` | Database password. |
| `MYSQL_ROOT_PASSWORD` | `root` | MySQL root password (Docker Compose). |
| `SCOPEPILOT_CORS_ORIGINS` | `http://localhost:3000` | Comma-separated allowed CORS origins for `/api/**`. |
| `SCOPEPILOT_T2_TOKEN_TTL_MINUTES` | `10` | Lifetime (minutes) for single-use payload-bound T2 approval tokens. |
| `SCOPEPILOT_EMAIL_SANDBOX` | `true` | Runs Resend email delivery in sandbox mode (`resend-sandbox`). |
| `SCOPEPILOT_EMAIL_SIMULATE_FAILURES` | `0` | Default consecutive email failures to simulate (`1` = succeeds on retry; `2+` = triggers `wa.me` fallback). |
| `SCOPEPILOT_AGENT_STEP_TIMEOUT_MS` | `5000` | Per-tool execution timeout inside the 2-phase agent loop. |
| `SCOPEPILOT_WORK_HOURS_PER_DAY` | `6` | Deterministic workday divisor used to calculate deadline shifts. |

---

## Running with Docker Compose

```bash
cd backend
docker compose up -d --build
```

Verify readiness and inspect OpenAPI docs:

```bash
curl -s http://localhost:8080/actuator/health/readiness
```

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Stop and wipe volumes: `docker compose down -v`

---

## Running Tests

### Unit & Guardrail Suite (No Docker Required)

`DemoSeedIntegrationTest` is tagged `@Tag("integration")` and excluded from the default Surefire run so all unit/slice tests run without Docker:

```bash
cd backend
./mvnw test        # Windows: .\mvnw.cmd test
```

### Full Integration Suite (Requires Docker for Testcontainers MySQL 8.4)

```bash
cd backend
./mvnw test -Pintegration
```

---

## End-to-End Smoke Test Sequence (`curl`)

> All audit, finding, run, and action outputs include `"disclaimer": "Estimate only, not legal advice."`.

### 1. Seed Synthetic Demo Project (`POST /api/v1/demo/seed`)

```bash
curl -s -X POST http://localhost:8080/api/v1/demo/seed
```

Assume `PROJECT_ID=1` from the response.

### 2. F1 — Resolve Ambiguous Clause (`ask_user`), Confirm Item, & Update Milestone

```bash
# List ambiguous agreement items
curl -s http://localhost:8080/api/v1/projects/1/agreement-items/clarifications

# Resolve the ambiguous REVISION_LIMIT item (e.g., itemId=6)
curl -s -X POST http://localhost:8080/api/v1/projects/1/agreement-items/6/resolve \
  -H "Content-Type: application/json" \
  -d '{"answer":"2"}'

# Confirm the DEADLINE item (e.g., itemId=5)
curl -s -X PUT http://localhost:8080/api/v1/projects/1/agreement-items/5 \
  -H "Content-Type: application/json" \
  -d '{
    "type":"DEADLINE",
    "value":"2027-01-15",
    "sourceQuote":"The project is due on January 15, 2027.",
    "page":3,
    "confirmationStatus":"CONFIRMED"
  }'

# Confirm milestone 2 (e.g., milestoneId=2) as UNPAID with past due date
curl -s -X PATCH http://localhost:8080/api/v1/projects/1/milestones/2/status \
  -H "Content-Type: application/json" \
  -d '{"status":"UNPAID","dueDate":"2026-12-20"}'
```

### 3. F2 — Import WhatsApp Chat Export (Idempotent `dedup_hash`)

```bash
curl -s -X POST http://localhost:8080/api/v1/projects/1/chat/import \
  -H "Content-Type: application/json" \
  -d '{
    "format":"ANDROID",
    "freelancerName":"Harvlin",
    "dateOrder":"DMY",
    "sourceId":"toko-kopi-wa.txt",
    "text":"[21/12/2026, 09:00] Client: Could you also add a simple admin dashboard module?\n[21/12/2026, 09:05] Harvlin: Sure, I can include that too."
  }'
```

Re-running the exact same `POST` returns `"insertedCount": 0` and `"duplicateCount": 2`.

### 4. Agent Run + Live SSE / Step Polling + Resume

```bash
# Start 2-phase agent run (returns runId)
curl -s -X POST http://localhost:8080/api/v1/projects/1/runs \
  -H "Content-Type: application/json" \
  -d '{
    "goal":"Analyze the latest conversation with the client and estimate scope impact.",
    "impactItems":["Simple admin dashboard module"]
  }'

# Stream live TraceSteps over SSE (supports Last-Event-ID / afterSequence)
curl -N http://localhost:8080/api/v1/runs/<RUN_ID>/stream

# Polling fallback for serverless/proxy environments
curl -s -X POST "http://localhost:8080/api/v1/runs/<RUN_ID>/step?afterSequence=-1"

# Resume a WAITING_FOR_USER run into ACTION phase
curl -s -X POST http://localhost:8080/api/v1/runs/<RUN_ID>/resume \
  -H "Content-Type: application/json" \
  -d '{
    "answer":"Proceed with client reply and change order draft.",
    "resolvedStrategy":"POLITELY_RESET",
    "tone":"WARM",
    "impactItems":["Simple admin dashboard module"]
  }'
```

### 5. Findings, F3 Strategy, Draft Edit, T2 Approval/Execution, PDF & `wa.me` Fallback

```bash
# Create an evidence-validated IMPLICIT_COMMITMENT finding (returns findingId=1)
curl -s -X POST http://localhost:8080/api/v1/projects/1/findings \
  -H "Content-Type: application/json" \
  -d '{
    "type":"IMPLICIT_COMMITMENT",
    "confidence":0.92,
    "evidencePayload":{
      "freelancer_message_quote":"Sure, I can include that too.",
      "client_request_quote":"Could you also add a simple admin dashboard module?",
      "impact_items":["Simple admin dashboard module"]
    }
  }'

# Select implicit-commitment strategy (creates DRAFT_CHANGE_ORDER, DRAFT_MESSAGE, FINALIZE_CHANGE_ORDER, SEND_EMAIL)
curl -s -X POST http://localhost:8080/api/v1/projects/1/findings/1/strategy \
  -H "Content-Type: application/json" \
  -d '{"strategy":"POLITELY_RESET","tone":"WARM"}'

# Edit a draft action (if edited after approval, invalidates any prior T2 token)
curl -s -X PUT http://localhost:8080/api/v1/actions/<FINALIZE_ACTION_ID> \
  -H "Content-Type: application/json" \
  -d '{"draftContent":"Change Order #1: Simple admin dashboard module (+12h, Rp1,200,000, +2 days)"}'

# Approve T2 action -> mints single-use 10-minute token + SHA-256 payloadHash
curl -s -X POST http://localhost:8080/api/v1/actions/<FINALIZE_ACTION_ID>/approve

# Execute FINALIZE_CHANGE_ORDER (shifts project DEADLINE & SCHEDULED reminders)
curl -s -X POST http://localhost:8080/api/v1/actions/<FINALIZE_ACTION_ID>/execute \
  -H "Content-Type: application/json" \
  -d '{"approvalToken":"<TOKEN>","expectedPayloadHash":"<PAYLOAD_HASH>"}'

# Download generated Change Order PDF
curl -s -o change-order.pdf http://localhost:8080/api/v1/actions/<FINALIZE_ACTION_ID>/change-order.pdf

# Approve & execute SEND_EMAIL with simulated failure (1 retry -> wa.me fallback)
curl -s -X POST http://localhost:8080/api/v1/actions/<EMAIL_ACTION_ID>/approve
curl -s -X POST http://localhost:8080/api/v1/actions/<EMAIL_ACTION_ID>/execute \
  -H "Content-Type: application/json" \
  -d '{
    "approvalToken":"<EMAIL_TOKEN>",
    "recipientEmail":"client@tokokopi.id",
    "recipientPhone":"628123456789",
    "simulateEmailFailures":2
  }'
```

### 6. Privacy Cleanup (`DELETE /api/v1/projects/{id}`)

```bash
curl -s -X DELETE http://localhost:8080/api/v1/projects/1
```
