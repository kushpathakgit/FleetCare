# Testing Strategy

FleetCare verifies correctness across three layers:

1. **Unit Tests (JUnit 5 + Mockito)** — Fast, deterministic tests for pure business rules and failure handling:
   - `WorkOrderStateMachineTest` (all valid & invalid transitions, terminal states)
   - `MaintenanceDueCalculatorTest` (time/mileage/"whichever comes first", occurrence keys)
   - `JwtServiceTest` (signing, expiry, wrong secret)
   - `AiAndRedisResilienceTest` (unconfigured AI, provider timeout, structured DTO normalization + forced `reviewRequired`, RAG empty-chunk refusal, Redis rate limiting + fail-open, dashboard cache fail-open)
   - `OutboxPublisherResilienceTest` (Kafka outage backoff, recovery publishing, max-retry `FAILED`)
2. **Integration, API, Security & Concurrency Tests (Testcontainers)** — `FleetCareIntegrationTest` spins up **real** `pgvector/pgvector:pg16`, `redis:7.4-alpine`, and `apache/kafka:3.9.0` containers with Flyway migrations and MockMvc.
3. **Performance Scripts (k6)** — Load test scripts under `performance/` targeting 50 virtual users over 5 minutes (`vehicles-list.js`, `dashboard.js`, `work-orders.js`).

Coverage is measured by **JaCoCo** (`mvn test jacoco:report`), targeting ≥ 75% overall line coverage.
