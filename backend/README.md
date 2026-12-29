# ScopePilot Backend

Spring Boot 4.2.1 (Java 21) + MySQL 8.4 backend for **ScopePilot** — an agentic contract and WhatsApp conversation auditor that protects freelancer revenue with evidence-backed findings, deterministic impact math, and server-enforced T2 approval tokens.

> **Disclaimer:** All synthetic demo outputs, findings, actions, run exports, and change-order PDFs carry the notice: **"Estimate only, not legal advice."**

---

## Environment Variables

Copy [`.env.example`](.env.example) for local overrides. Never commit real credentials.

| Variable | Default | Description |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `local` (`prod` in Docker/hosting) | `prod` enforces `validate`/`none` schema checks, locks Actuator to `/actuator/health`, and emits structured JSON logs. |
| `SPRING_JPA_DDL_AUTO` | `validate` (`update` in `local`) | Hibernate DDL mode (`validate` required in `prod` via `DdlAutoGuard`; Flyway `V1`–`V4` own migrations). |
| `MYSQL_HOST` | `localhost` (`mysql` in Compose) | MySQL 8.4+ hostname. |
| `MYSQL_PORT` | `3306` | MySQL port. |
| `MYSQL_DATABASE` | `scopepilot` | Database name. |
| `MYSQL_USER` | `scopepilot` | Database username. |
| `MYSQL_PASSWORD` | `scopepilot` | Database password. |
| `MYSQL_ROOT_PASSWORD` | `root` | MySQL root password (Docker Compose only). |
| `SCOPEPILOT_CORS_ORIGINS` | `http://localhost:3000` | Comma-separated allowed origins/patterns (e.g., `http://localhost:3000,https://scopepilot.vercel.app,https://*.vercel.app`). |
| `GEMINI_API_KEY` | _(blank)_ | Gemini API key for function-calling & baseline evaluation; falls back cleanly to deterministic mode when unset. |
| `GEMINI_MODEL` | `gemini-2.5-flash` | Gemini model ID. |
| `GEMINI_ENABLED` | `true` | Enables Gemini calls when `GEMINI_API_KEY` is non-empty. |
| `SCOPEPILOT_AGENT_STEP_TIMEOUT_MS` | `20000` | Per-tool timeout (ms) in the 3-phase agent loop (with 1 automatic retry). |
| `SCOPEPILOT_AGENT_MAX_BUDGET` | `25` | Max tool calls per run across Triage (6), Verification (3/candidate), and Impact & Action Pack (8). |
| `SCOPEPILOT_WORK_HOURS_PER_DAY` | `6` | Deterministic workday divisor for deadline-shift math. |
| `SCOPEPILOT_T2_TOKEN_TTL_MINUTES` | `10` | TTL (minutes) for single-use SHA-256 payload-bound T2 approval tokens (`approval_tokens` table). |
| `SCOPEPILOT_EMAIL_SANDBOX` | `true` | Runs Resend email delivery in sandbox mode (`resend-sandbox`). |
| `SCOPEPILOT_EMAIL_SIMULATE_FAILURES` | `0` | Simulated email failures (`1` = recovers on retry; `2+` = triggers `wa.me` fallback). |
| `SCOPEPILOT_PDF_SIMULATE_FAILURES` | `0` | Simulated PDF generator failures (`1` = recovers on retry; `2+` = triggers plain-text change order fallback). |
| `SCOPEPILOT_RATE_LIMIT_ENABLED` | `true` | Enables per-IP in-memory rate limiting on `/api/v1/demo/reset`, `/api/v1/projects/*/runs`, and `/agreements/ingest-pdf`. |
| `SCOPEPILOT_RATE_LIMIT_PER_MINUTE` | `15` | Requests per minute per IP per expensive endpoint bucket. |

---

## Local Development

Run against a local MySQL 8.4 instance using the `local` profile:

```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
# Windows:
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

---

## Test Suites

### 1. Unit, Security & Dataset Schema Suite (No Docker Required)

`@Tag("integration")` and `@Tag("eval")` tests are excluded by default so unit/security/schema checks run offline:

```bash
cd backend
./mvnw clean test        # Windows: .\mvnw.cmd clean test
```

### 2. MySQL 8.4 Integration Suite (Requires Docker / Testcontainers)

```bash
cd backend
./mvnw test -Pintegration   # Windows: .\mvnw.cmd test -Pintegration
```

### 3. Live Synthetic Evaluation + Single-Prompt Baseline (`@Tag("eval")`)

Set `GEMINI_API_KEY` to include the live `SinglePromptBaselineEvaluator` comparison alongside ScopePilot's metrics across all 3 colloquial Indonesian datasets (`web_coffee_shop.json`, `logo_umkm.json`, `video_promo.json`):

```bash
# Bash
GEMINI_API_KEY="your-key" ./mvnw test -Peval -Dtest=EvaluationHarnessTest

# PowerShell
$env:GEMINI_API_KEY="your-key"; .\mvnw.cmd test -Peval "-Dtest=EvaluationHarnessTest"
```

### 4. OpenAPI Contract Export (For Frontend Type Generation)

`OpenApiContractExportTest` exports the live `/v3/api-docs` schema to [`../docs/openapi.json`](../docs/openapi.json):

```bash
cd backend
.\mvnw.cmd test "-Dtest=OpenApiContractExportTest"
```

---

## Docker Compose & Cloud Deployment (Railway / Render / Cloud Run)

### Docker Compose (Local Full Stack with MySQL 8.4)

```bash
cd backend
docker compose up -d --build
curl -s http://localhost:8080/actuator/health
```

### Deploying the Container (`backend/Dockerfile`) to Managed Hosting

1. Provision a managed **MySQL 8.4** database (Railway MySQL, PlanetScale/RDS, or Cloud SQL) and create schema `scopepilot`.
2. Build and deploy from `backend/Dockerfile` on Railway, Render, or Google Cloud Run (exposes port `8080`).
3. Configure these environment variables on the host:
   - `SPRING_PROFILES_ACTIVE=prod`
   - `SPRING_JPA_DDL_AUTO=validate`
   - `MYSQL_HOST`, `MYSQL_PORT`, `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`
   - `SCOPEPILOT_CORS_ORIGINS=https://<your-vercel-app>.vercel.app,https://*.vercel.app`
   - `GEMINI_API_KEY`, `GEMINI_MODEL=gemini-2.5-flash`, `GEMINI_ENABLED=true`
   - `SCOPEPILOT_RATE_LIMIT_ENABLED=true`, `SCOPEPILOT_RATE_LIMIT_PER_MINUTE=15`
   - `SCOPEPILOT_T2_TOKEN_TTL_MINUTES=10`, `SCOPEPILOT_AGENT_STEP_TIMEOUT_MS=20000`, `SCOPEPILOT_AGENT_MAX_BUDGET=25`
4. Point the platform liveness/readiness check to `GET /actuator/health` (returns `{"status":"UP"}`).

---

## Smoke-Test Sequence (`curl`)

> All audit, finding, run, hidden-bill, and action outputs include `"disclaimer": "Estimate only, not legal advice."`.

```bash
# 1. Seed / reset 3 synthetic Indonesian demo projects
curl -s -X POST http://localhost:8080/api/v1/demo/reset

# 2. Check hidden bill & findings (Coffee Shop projectId=1)
curl -s http://localhost:8080/api/v1/projects/1/hidden-bill
curl -s http://localhost:8080/api/v1/projects/1/findings

# 3. Start 3-phase / 25-budget agent run + export run trace & metrics
curl -s -X POST http://localhost:8080/api/v1/projects/1/runs \
  -H "Content-Type: application/json" \
  -d '{"goal":"Analyze scope, revisions, and payment risks","impactItems":["Simple admin dashboard module"]}'
curl -s http://localhost:8080/api/v1/runs/<RUN_ID>/export

# 4. Privacy cleanup
curl -s -X DELETE http://localhost:8080/api/v1/projects/1
```
