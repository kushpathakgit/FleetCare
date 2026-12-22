# FleetCare

A production-oriented, multi-tenant **fleet maintenance and operations management SaaS platform** built as a **modular monolith** with **Java 21, Spring Boot 3.5, PostgreSQL + pgvector, Redis, Apache Kafka (KRaft), Spring AI, and React + TypeScript**.

> **Start learning the codebase:** open [`docs/START-HERE.md`](docs/START-HERE.md) for the recommended study order, key files, and end-to-end execution traces.

---

## Features & Modules

- **Multi-Tenant Auth & RBAC (`identity`, `organization`):** JWT access tokens, SHA-256 hashed rotating refresh tokens, BCrypt passwords, live DB membership checks, roles (`SUPER_ADMIN`, `FLEET_ADMIN`, `FLEET_MANAGER`, `TECHNICIAN`).
- **Fleet Management (`fleet`):** Vehicle CRUD, search/filter/sort/pagination, per-tenant unique VIN & registration, **monotonic odometer tracking** guarded by `PESSIMISTIC_WRITE` row locks.
- **Preventive Maintenance Engine (`maintenance`):** Time & mileage interval plans ("whichever comes first"), hourly scheduler + manual trigger, duplicate work order prevention via partial unique index `uq_wo_preventive_occurrence`.
- **Work Order Management (`workorder`):** Enforced state machine (`CREATED → TRIAGED → ASSIGNED → IN_PROGRESS ↔ WAITING_FOR_PARTS → COMPLETED`, plus early `CANCELLED`), optimistic locking (`@Version`), parts & cost tracking, atomic completion creating immutable `MaintenanceRecord`, updating vehicle/maintenance state, and inserting `WORK_ORDER_COMPLETED` outbox event in one transaction.
- **Technician Management (`technician`):** Roster, specializations, org-scoped assignments, active workload metrics, assignment history.
- **Inspection Management (`inspection`):** Draft/submit inspections, defects, document attachments, follow-up work order generation, AI triage summarization.
- **Document Management (`document`):** Metadata in PostgreSQL, binaries in object storage (`LocalDocumentStorageProvider` for dev, `S3DocumentStorageProvider` with presigned URLs for AWS).
- **Transactional Outbox & Kafka (`messaging`):** `FOR UPDATE SKIP LOCKED` relay publisher, exponential backoff, topics + `.DLT` dead-letter topics, consumer-side idempotency via `processed_events`.
- **Redis (`analytics`, `ai`):** Organization-scoped dashboard caching (60s TTL + event-driven invalidation) and AI endpoint rate limiting (10 req/user/min). Both fail open if Redis is unavailable.
- **Spring AI & pgvector (`ai`):**
  - *Feature A:* Structured inspection report summarizer (`ChatClient`, timeout guard, mandatory `reviewRequired=true`).
  - *Feature B:* Organization-isolated RAG maintenance manual assistant (`PagePdfDocumentReader` → overlapping chunks → `EmbeddingModel` → pgvector cosine search → cited answers or insufficient-evidence refusal).
- **Observability:** Spring Boot Actuator, Micrometer, Prometheus scraping, pre-provisioned Grafana dashboard, structured JSON logging (`prod` profile).
- **Frontend (`frontend/`):** Responsive React 19 + TypeScript + Vite + Tailwind CSS + Recharts SaaS dashboard covering all 15 pages.

---

## Quick Start (Docker Compose)

```bash
cp .env.example .env
docker compose up --build
```

| Service | URL |
|---|---|
| Frontend | http://localhost:5173 |
| Backend API | http://localhost:8080/api/v1 |
| Swagger UI (dev) | http://localhost:8080/swagger-ui.html |
| Actuator Health | http://localhost:8080/actuator/health |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3001 |

Optional Spring AI configuration: set `AI_ENABLED=true` and choose `AI_PROVIDER=google-genai` (default, `GEMINI_API_KEY` + `gemini-3.5-flash-lite`) or `AI_PROVIDER=ollama` (`OLLAMA_BASE_URL=http://host.docker.internal:11434` + `gemma4:latest`). RAG embeddings use Google GenAI `gemini-embedding-001` (1536 dims) separately from chat. See [`docs/AI_CONFIGURATION.md`](docs/AI_CONFIGURATION.md). Core FleetCare workflows run cleanly with `AI_ENABLED=false`.

---

## Repository Structure

```text
FleetCare/
├── backend/              # Spring Boot 3.5.16 + Java 21 modular monolith + Flyway + tests
├── frontend/             # React + TypeScript + Vite + Tailwind CSS dashboard
├── infra/                # Prometheus, Grafana dashboard, Caddyfile, DB backup script
├── performance/          # k6 load testing scripts
├── docs/                 # Architecture, flows, testing, deployment & 50+ interview Q&A
├── .github/workflows/    # CI (tests + coverage + build) & AWS ECR/EC2 deploy workflow
├── docker-compose.yml    # Full local stack (Postgres+pgvector, Redis, Kafka, Prom, Grafana)
├── docker-compose.prod.yml
└── .env.example
```

## Documentation Index
- [START-HERE.md](docs/START-HERE.md) — Personal learning roadmap
- [Architecture Docs](docs/architecture/) — System, modules, DB, Redis, Kafka, outbox, idempotency, maintenance engine, Spring AI, RAG
- [Flow Docs](docs/flows/) — Auth, vehicle registration, maintenance due, work order lifecycle & completion, Kafka, ingestion, RAG Q&A
- [Testing & Quality Evaluation](docs/testing/) — Strategy, test cases, k6 guide, weighted ISO/IEC 25010 evaluation
- [Deployment Guides](docs/deployment/) — Local, Docker, AWS EC2 preparation
- [Interview Preparation](docs/interview/) — Implementation walkthrough, trade-offs, and 50+ project-specific Q&A
