# FleetCare — START HERE (Your Personal Learning Guide)

Welcome! This project was built so you can trace **every real backend engineering pattern** line by line and explain it confidently in Java Backend / SDE-1 interviews.

Follow this exact study order. Do not rush through every file at once — trace one flow at a time.

---

## Step 1 — Run FleetCare Locally

```bash
cp .env.example .env
docker compose up --build
```

- **Frontend UI:** http://localhost:5173
- **Backend API:** http://localhost:8080/api/v1
- **Swagger UI (dev):** http://localhost:8080/swagger-ui.html
- **Actuator Health:** http://localhost:8080/actuator/health
- **Prometheus:** http://localhost:9090
- **Grafana:** http://localhost:3001 (default `admin` / `admin` unless changed in `.env`)

Register your first organization via the UI (or `POST /api/v1/auth/register`).

---

## Step 2 — Recommended Codebase Study Order

### Day 1: Foundation, Auth & Multi-Tenant Isolation
Open these files in order:
1. `backend/src/main/resources/db/migration/V1__init_schema.sql` — Notice how every tenant table has `organization_id` and composite foreign keys like `FOREIGN KEY (vehicle_id, organization_id) REFERENCES vehicles(id, organization_id)`.
2. `common/security/JwtService.java` — Access token generation (`sub`, `orgId`, `role`, `type=access`) and HMAC-SHA256 validation.
3. `common/security/JwtAuthenticationFilter.java` — Reads JWT, verifies **live** active `OrgMembership` in DB, populates `SecurityContextHolder` + `MDC`.
4. `common/security/TenantContext.java` — Single source of truth (`currentOrgId()`, `currentUserId()`, `currentRole()`).
5. `identity/AuthService.java` — Registration creates `Organization` + `User` + `OrgMembership(FLEET_ADMIN)` atomically; refresh tokens are SHA-256 hashed and rotated on every use.

**Try it:** Register two orgs, create a vehicle in Org A, try `GET /api/v1/vehicles/{id}` with Org B's token → returns `404 Not Found`.

### Day 2: Fleet, Concurrency & Preventive Maintenance
1. `fleet/Vehicle.java` & `fleet/VehicleRepository.java` — Notice `@Version` for edits AND `@Lock(LockModeType.PESSIMISTIC_WRITE)` for odometer updates.
2. `fleet/VehicleService.java` → `recordOdometer(...)` — Why we use `SELECT ... FOR UPDATE` to guarantee monotonic mileage under concurrent requests.
3. `maintenance/MaintenanceDueCalculator.java` — Pure domain logic implementing "whichever comes first" (time vs mileage) + stable occurrence key.
4. `maintenance/MaintenanceEngineService.java` → `runCheckForOrganization(...)` — Evaluates schedules, creates preventive work orders, skips duplicates using `uq_wo_preventive_occurrence`.

### Day 3: Work Order State Machine, Optimistic Locking & Atomic Completion
1. `workorder/WorkOrderStateMachine.java` — Explicit transition map; invalid jumps throw `ConflictException` (HTTP 409).
2. `workorder/WorkOrderService.java` → `transitionStatus(...)`, `assignTechnician(...)`, `complete(...)`.
3. Trace `complete(...)` line by line:
   - Checks `@Version` & state machine (`IN_PROGRESS → COMPLETED`)
   - Locks vehicle row & validates odometer
   - Inserts immutable `MaintenanceRecord`
   - Updates `Vehicle.lastServiceDate/Km` & sets `ACTIVE`
   - Resets `VehicleMaintenanceState`
   - Inserts `WORK_ORDER_COMPLETED` into `outbox_events` in the **same transaction**
   - Registers `TransactionSynchronization.afterCommit()` to evict Redis dashboard cache

### Day 4: Transactional Outbox, Kafka & Idempotency
1. `messaging/outbox/OutboxService.java` — Uses `Propagation.MANDATORY` so it can never be called outside a DB transaction.
2. `messaging/outbox/OutboxEventRepository.java` — Uses `FOR UPDATE SKIP LOCKED` for multi-instance safe polling.
3. `messaging/outbox/OutboxPublisher.java` — Sends to Kafka, marks `PUBLISHED`, or records exponential backoff on outage.
4. `messaging/producer/KafkaConfig.java` — Topics + `.DLT` dead-letter topics + `DefaultErrorHandler` (3 retries × 2s).
5. `messaging/idempotency/ProcessedEventRepository.java` + `IdempotentEventExecutor.java` — `INSERT ... ON CONFLICT DO NOTHING` inside the same transaction as consumer side effects.
6. `messaging/consumer/FleetCareEventConsumers.java` — Creates `Notification` rows, evicts Redis cache, triggers PDF ingestion.

### Day 5: Redis Caching, Rate Limiting & Spring AI RAG
1. `analytics/DashboardCacheService.java` — Org-scoped key `fleetcare:dashboard:{orgId}:monthly`, 60s TTL, fails open if Redis is down.
2. `ai/service/AiRateLimiterService.java` — Fixed-window Redis counter (10 req/user/min), fails open on outage.
3. `ai/service/InspectionSummarizerService.java` — Spring AI `ChatClient`, structured DTO mapping, timeout via `CompletableFuture.get(...)`, `reviewRequired=true`.
4. `ai/ingestion/DocumentIngestionService.java` — `PagePdfDocumentReader`, overlapping chunker, `EmbeddingModel.embed(...)`.
5. `ai/ingestion/DocumentChunkRepository.java` — pgvector cosine similarity query with mandatory `WHERE organization_id = ?`.
6. `ai/rag/RagAssistantService.java` — Strict grounding prompt, source citations, insufficient-evidence refusal.

---

## Step 3 — Read Next for Interviews
1. [AI Configuration Guide](AI_CONFIGURATION.md) — Gemini vs. Ollama setup, provider switching, and RAG embedding compatibility.
2. [Implementation Walkthrough](interview/implementation-walkthrough.md) — Exact class-by-class execution traces.
3. [Architecture Explanation](interview/architecture-explanation.md) — How to pitch FleetCare in 2 minutes.
4. [Trade-offs & Limitations](interview/tradeoffs-and-limitations.md) — Honest engineering depth.
5. [Java Backend Q&A](interview/java-backend-questions.md) + [Kafka Q&A](interview/kafka-questions.md) + [Spring AI Q&A](interview/spring-ai-questions.md).
