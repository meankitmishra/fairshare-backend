# FairShare — Backend

> The offline-first, double-entry-ledger backend for **FairShare**, a group expense-splitting app. Built as a **Spring Modulith modular monolith** on Java 21, with an exact-money financial core, an idempotent offline-first sync protocol, and enforced module boundaries.

![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0-6DB33F)
![Spring Modulith](https://img.shields.io/badge/Spring%20Modulith-2.0-6DB33F)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-blue)
![Deployed on Railway](https://img.shields.io/badge/Deployed%20on-Railway-8A2BE2)

**Live:** https://fairshare-backend-production-e54c.up.railway.app · health check: [`/actuator/health`](https://fairshare-backend-production-e54c.up.railway.app/actuator/health)

---

## Overview

FairShare lets a group of people track shared expenses, see who owes whom, and settle up — working fully **offline** and syncing cleanly across devices. This repository is the **backend**: the source of truth for balances, the sync engine, and the domain logic.

Two design choices define the project:

1. **A real double-entry ledger.** Every expense and settlement posts immutable, zero-sum ledger entries. Balances are *derived* from the ledger, never stored ad hoc — the same discipline accounting systems use, so the numbers are always provably consistent.
2. **Offline-first from day one.** The client owns a local database and a mutation queue; the backend exposes an idempotent delta-sync protocol. This isn't retrofitted — it's baked into every write path.

The mobile client (React Native / Expo) lives in a **separate repository**; this backend is client-agnostic and driven purely by its API contracts.

---

## Design principles

- **Modular monolith with enforced boundaries** — one deployable, but internally split into bounded modules whose boundaries are verified in CI.
- **Entities never cross module boundaries** — modules talk only through published `api` surfaces and events.
- **Double-entry, zero-sum ledger** — the financial core is provably consistent; balances are projections.
- **Exact money** — integer *minor units* (never floats), currency-safe arithmetic, largest-remainder rounding so split shares always sum back to the total.
- **Client-generated UUIDv4 primary keys** — so an offline device can create records that never collide on sync.
- **Idempotent, offline-first sync** — every mutation carries a client mutation ID; retries are safe.
- **Optimistic concurrency** — `@Version` on financial entities; conflicting edits surface for user resolution rather than silently losing data.
- **Event-driven** — modules publish domain events (via `AFTER_COMMIT` / transactional outbox) rather than calling each other directly.
- **Polyglot isolation** — the OCR smart-scan (v1) is an **LLM-based Python microservice**, kept strictly isolated from the Java financial core.

---

## Tech stack

| Area | Choice |
|---|---|
| Language / runtime | **Java 21** |
| Framework | **Spring Boot 4.0.6** |
| Modularity | **Spring Modulith 2.0.5** (`verify()` + ArchUnit boundary tests) |
| Persistence | **PostgreSQL** + **Hibernate ORM 7.2**, **Flyway** migrations |
| Cache / sessions | **Redis** (refresh tokens, balance snapshots) |
| Object storage | S3-compatible client → **Cloudflare R2** (receipts) |
| Build | **Gradle 8.14.3** (wrapper + version catalog) |
| Code style | **Spotless** (google-java-format) |
| Testing | **Testcontainers 2.0.5** (real Postgres/Redis in tests) |
| Observability | **Micrometer → Prometheus**, **OpenTelemetry** (OTLP), ECS-format structured JSON logs with trace IDs |
| Container | Multi-stage **Dockerfile** |
| CI / CD | **GitHub Actions** (build, test, Spotless) · **Railway** (auto-deploy on merge to `main`) |

> This is a deliberately fresh stack (Boot 4, Modulith 2, Hibernate 7, Testcontainers 2). Versions are pinned via the Gradle version catalog.

---

## Architecture

### Modular monolith

The application is a single deployable split into **13 bounded modules** under `com.fairshare.backend`, using **package-by-feature-then-layer**: each module exposes a public `api` package (`@NamedInterface`) over a package-private `internal` package. Cross-module access is allowed **only** through a module's `api`; internals and entities never leak across boundaries. This is enforced at build time by Spring Modulith `verify()` and ArchUnit tests that fail CI on any cross-module internal import or dependency cycle — the architectural equivalent of a compile error.

| Module | Responsibility | Milestone |
|---|---|---|
| `auth` | Registration, login, JWT + refresh-token rotation, sessions, email verification, password reset, rate limiting, lockout | MVP |
| `profile` | User profiles, display name, base currency | MVP |
| `groups` | Group creation, membership & roles, secure invite links, placeholder ("ghost") members | MVP |
| `expense` | Expenses, split strategies (equal split for MVP), payers, FX-rate snapshot, optimistic locking | MVP |
| `ledger` | Immutable double-entry ledger, posting/reversal, zero-sum invariant, balance projection + Redis snapshot cache | MVP |
| `settlement` | Manual settlements (payer → payee), reversals, signed ledger postings | MVP |
| `sync` | Offline-first delta sync: `change_log`, `processed_mutations`, `/sync` endpoints | MVP |
| `notifications` | Push delivery (FCM/APNs), device-token registration, event-driven | MVP |
| `activity` | Group activity feed / audit timeline | MVP (basic) → v1 (full audit log) |
| `receipts` | Receipt image upload to object storage, signed URLs, association with expenses | MVP (manual attach) |
| `ocr` | Receipt smart-scan orchestration — integrates the LLM-based Python microservice | **v1** |
| `payments` | Payment-gateway settlement (UPI / Venmo / Stripe) | **v1** |
| `analytics` | Spending analytics & budgets | **v1** |

### Financial core (the ledger)

All money movement flows through an **immutable, append-only ledger**. Creating an expense posts balanced entries; editing it *reverses and reposts* atomically; deleting reverses. A zero-sum invariant is asserted on every write path, so the books always balance. Net balances are a **projection** over ledger entries, cached in Redis with event-driven invalidation. Money is stored as **integer minor units** with per-currency precision (ISO 4217 — e.g. 2 decimals for USD, 0 for JPY, 3 for BHD), and split shares use **largest-remainder rounding** so they always sum exactly to the total.

### Offline-first sync protocol

Every write appends a row to a `change_log` **in the same transaction** as the write itself. Clients pull deltas and push mutations through two endpoints:

- `GET /sync?since={cursor}` — pull all changes after a monotonic cursor.
- `POST /sync/mutations` — push queued mutations; deduplicated via `client_mutation_id` (idempotent) and version-checked for optimistic-concurrency conflicts.

This lets the client apply changes optimistically offline and converge cleanly on reconnect, with financial-field conflicts surfaced for user resolution — no lost updates.

### OCR smart-scan — LLM-based Python microservice (v1)

Receipt **smart-scan** (extracting itemized line-items from a photo for itemized splitting) is a **v1** feature, implemented as a **separate Python microservice that uses a vision-capable LLM** to turn a receipt image into structured data. It is kept **strictly isolated from the Java financial core**: the Java `ocr` module only orchestrates requests to and results from the Python service, and no LLM output touches money math without validation. This polyglot boundary keeps the deterministic financial logic (Java) cleanly separated from the probabilistic extraction logic (Python/LLM).

---

## Project structure

```
com.fairshare.backend
├── shared/              # shared kernel — Money, currencies, largest-remainder rounding
├── auth/
│   ├── api/             # public surface (@NamedInterface) — the only cross-module entry point
│   └── internal/        # package-private: entities, services, repositories, controllers
├── ledger/
│   ├── api/
│   └── internal/
├── groups/  expense/  settlement/  sync/  profile/
├── receipts/  ocr/  payments/  analytics/
├── notifications/  activity/
└── FairshareBackendApplication.java
```

Every module follows the same `api/` + `internal/` shape. Boundary rules are verified by a Spring Modulith test in the test suite.

---

## Roadmap & status

FairShare is built as a dependency-ordered sequence of steps (see the companion MVP Build Plan). Below is the **backend** slice; mobile-only steps live in the client repo.

### MVP — backend

**Completed**
- [x] **Modular monolith scaffold** — 13 bounded modules, `api`/`internal` boundaries enforced via Modulith + ArchUnit, GitHub Actions CI, branch protection.
- [x] **Infrastructure & observability baseline** — PostgreSQL, Redis, Flyway, S3-compatible storage client, Micrometer/Prometheus metrics, OpenTelemetry tracing, structured JSON logging with trace IDs; **deployed to Railway with CD on merge to `main`**.

**In progress**
- [ ] **Shared kernel — Money, currencies, rounding** — immutable `Money` value object, per-currency precision, largest-remainder distribution *(current focus)*.

**To do**
- [ ] **Auth** — email/password, JWT + refresh rotation, verification, password reset, rate limiting, lockout.
- [ ] **Ledger** — immutable double-entry entries, posting/reversal, zero-sum invariant, balance projection + Redis cache.
- [ ] **Sync backend** — `change_log`, `processed_mutations`, `GET /sync?since=`, `POST /sync/mutations`.
- [ ] **Groups + invites** — creation, membership/roles, invite links, placeholder members.
- [ ] **Expense (equal split)** — entities with optimistic locking, `EqualSplitStrategy`, single payer, FX snapshot; ledger wiring.
- [ ] **Receipts (manual attach)** — image upload, signed URLs *(wire the Cloudflare R2 backend here)*.
- [ ] **Settlement** — record and reverse manual settlements, signed ledger postings.
- [ ] **Conflict detection & resolution** — version-based optimistic-concurrency handling on the push endpoint.
- [ ] **Push notifications** — FCM/APNs, device-token registration, `AFTER_COMMIT` delivery.
- [ ] **Activity feed** *(optional)* — read-only group timeline from domain events.

> **Open infra loose end:** the Cloudflare R2 object-storage backend is provisioned lazily and currently unwired — the app boots healthy without it. Wire it before the Receipts step.

### v1 — post-MVP (planned)

- [ ] Unequal splits (exact / percentage / shares)
- [ ] Multiple payers per expense
- [ ] Payment-gateway settlement — UPI / Venmo / Stripe (`payments`)
- [ ] Debt-simplification engine
- [ ] **OCR smart-scan + itemized splitting — LLM-based Python microservice (`ocr`)**
- [ ] Recurring expenses
- [ ] Analytics & budgets (`analytics`)
- [ ] MFA + social/biometric authentication factors
- [ ] Dispute tooling
- [ ] Export + Splitwise import
- [ ] Placeholder-to-account merge
- [ ] Full immutable audit log
- [ ] Reminders / nudges

---

## Getting started

### Prerequisites

- **JDK 21**
- **Docker** (for local PostgreSQL + Redis, and for the Testcontainers-based test suite)

### Run locally

```bash
# 1. Clone
git clone https://github.com/meankitmishra/fairshare-backend.git
cd fairshare-backend

# 2. Start PostgreSQL and Redis (if you don't already have them running)
docker run -d --name fairshare-pg   -e POSTGRES_PASSWORD=postgres -p 5432:5432 postgres:16
docker run -d --name fairshare-redis -p 6379:6379 redis:7

# 3. Configure environment (see application.yml for the full list)
#    e.g. datasource URL/credentials, Redis URL, storage vars

# 4. Run
./gradlew bootRun
```

The app starts on `http://localhost:8080`. Verify with:

```bash
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

### Testing

```bash
./gradlew test        # unit + integration tests (spins up real Postgres/Redis via Testcontainers — Docker must be running)
./gradlew build       # full build incl. tests + Spotless checks
```

Module boundaries are verified as part of the test suite (Spring Modulith `verify()`), so an illegal cross-module import fails the build.

---

## Deployment

The service is containerized via a multi-stage `Dockerfile` and hosted on **Railway** with **continuous deployment**: merging to `main` triggers an automatic build and deploy. The live instance is at the URL above; `/actuator/health` is the deployment health probe.

```bash
docker build -t fairshare-backend .
docker run -p 8080:8080 --env-file .env fairshare-backend
```

## Observability

- **Metrics** — Micrometer → Prometheus (`/actuator/prometheus`), tagged `application="fairshare"`.
- **Tracing** — OpenTelemetry (OTLP); Jaeger locally.
- **Logs** — ECS-format structured JSON with correlation/trace IDs.

---

## Related repositories
 
- **FairShare Mobile** — [`meankitmishra/fairshare-frontend`](https://github.com/meankitmishra/fairshare-frontend) — the React Native / Expo client (offline-first local DB via Drizzle + expo-sqlite, syncing against this backend).
## License

TBD.
