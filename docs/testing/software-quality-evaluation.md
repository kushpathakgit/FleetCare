# Software Quality Evaluation — FleetCare

> **Reference Standard:** ISO/IEC 25010 software product quality characteristics (used as a structured engineering reference only; this is **not** a formal ISO certification).

## Weighted Evaluation Model

| Quality Attribute | Weight | Rating (0–10) | Weighted Score | Evidence Summary |
|---|---:|---:|---:|---|
| Functional correctness | 25% | 9.0 | 2.25 | 46/46 JUnit + Testcontainers tests passing; core CRUD, state machine, preventive maintenance, inspections, docs, notifications, and AI status verified |
| Reliability and data integrity | 20% | 8.8 | 1.76 | Composite tenant FKs, partial unique index preventing duplicate preventive WOs, `PESSIMISTIC_WRITE` odometer lock, `@Version` optimistic lock, Transactional Outbox + idempotent consumers, fail-open Redis |
| Security | 20% | 8.5 | 1.70 | BCrypt passwords, JWT access + rotating SHA-256 refresh tokens, live DB membership check, RBAC `@PreAuthorize`, cross-tenant tests passing (HTTP 404/403/401) |
| Performance efficiency | 15% | 7.0 | 1.05 | Redis dashboard cache (60s TTL), pagination/sorting, bulk fetch avoiding N+1 on WO listing, partial outbox index. *Deducted:* k6 50-VU benchmark scripts are authored but **not executed** on this machine (`k6` CLI not installed) |
| Maintainability | 10% | 8.5 | 0.85 | Package-by-feature modular monolith, DTO separation, Flyway SQL migrations, centralized `GlobalExceptionHandler`, 78.4% JaCoCo line coverage, extensive docs |
| Deployment and operability | 10% | 8.2 | 0.82 | Multi-stage Dockerfiles, 7-service Docker Compose stack validated, Actuator/Prometheus/Grafana dashboard, JSON structured logs, GitHub Actions CI, EC2/Caddy/S3 prep (*not yet deployed live to AWS*) |
| **Total** | **100%** | — | **8.43 / 10** | Strong verified baseline; main open items are live k6 load testing & live AWS/LLM validation |

## Actual Measured Test & Coverage Results
- **Test run command:** `mvn test jacoco:report` (Java 21.0.12.1 Temurin, Spring Boot 3.5.16, Spring AI 1.1.8, Testcontainers 1.21.4)
- **Containers started during tests:** `pgvector/pgvector:pg16`, `redis:7.4-alpine`, `apache/kafka:3.9.0`
- **Total tests:** `46` — **Passed:** `46`, **Failed:** `0`, **Errors:** `0`, **Skipped:** `0`
- **Overall JaCoCo line coverage:** **78.4%** (`2054 / 2620` lines) — meets the `>= 75%` bundle target.

### Coverage by Package (Measured)
| Package | Lines Covered | Line Coverage |
|---|---:|---:|
| `com.fleetcare.fleet` | 186 / 200 | 93.0% |
| `com.fleetcare.ai.ingestion` | 94 / 103 | 91.3% |
| `com.fleetcare.analytics` | 81 / 89 | 91.0% |
| `com.fleetcare.inspection` | 150 / 166 | 90.4% |
| `com.fleetcare.common.security` | 117 / 133 | 88.0% |
| `com.fleetcare.identity` | 146 / 168 | 86.9% |
| `com.fleetcare.messaging.outbox` | 85 / 99 | 85.9% |
| `com.fleetcare.workorder` | 366 / 434 | 84.3% |
| `com.fleetcare.ai.service` | 55 / 69 | 79.7% |
| `com.fleetcare.organization` | 97 / 122 | 79.5% |
| `com.fleetcare.ai.controller` | 23 / 29 | 79.3% |
| `com.fleetcare.technician` | 109 / 140 | 77.9% |
| `com.fleetcare.messaging.producer` | 10 / 13 | 76.9% |
| `com.fleetcare.maintenance` | 219 / 302 | 72.5% |
| `com.fleetcare.common.audit` | 19 / 28 | 67.9% |
| `com.fleetcare.common.exception` | 27 / 41 | 65.9% |
| `com.fleetcare.document` | 157 / 253 | 62.1% |
| `com.fleetcare.notification` | 32 / 52 | 61.5% |
| `com.fleetcare.messaging.idempotency` | 14 / 25 | 56.0% |
| `com.fleetcare.common.util` | 9 / 17 | 52.9% |
| `com.fleetcare.messaging.consumer` | 38 / 87 | 43.7% |
| `com.fleetcare.ai.rag` | 20 / 50 | 40.0% |

## Key Findings & Bugs Caught by Testing
1. **`KAFKA-18281` listener validation error** with `apache/kafka:3.9.0` in Testcontainers — resolved by configuring `KAFKA_LISTENERS` without explicit `0.0.0.0` binding.
2. **Spring `UnexpectedRollbackException` in preventive maintenance check** — catching `ConflictException` thrown by a joined `@Transactional` method left the outer transaction marked rollback-only. Fixed in `MaintenanceEngineService` + `WorkOrderService.createPreventiveInNewTx` (`Propagation.REQUIRES_NEW` + pre-check).

## Honest Limitations
1. **No k6 benchmark measurements yet** (`k6` is not installed locally; see `docs/testing/performance-testing.md`).
2. **No live LLM API key tested** — Spring AI summarizer, PDF parsing, and pgvector cosine-similarity SQL were verified with mocked `ChatModel`/`EmbeddingModel` and real `pgvector` container, not against a live OpenAI/Groq endpoint.
3. **No live AWS S3 / EC2 deployment tested** — `LocalDocumentStorageProvider` verified end-to-end; `S3DocumentStorageProvider` compiles and is configured via environment variables for AWS deployment.
4. `com.fleetcare.messaging.consumer` (43.7%) and `com.fleetcare.ai.rag` (40.0%) have room for additional integration tests covering DLT routing and full LLM-grounded RAG answers.
