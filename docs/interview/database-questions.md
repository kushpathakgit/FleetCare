# Database, Transactions & Concurrency Interview Questions (10 Q&A)

**Q1. How do you guarantee odometer readings never decrease under concurrent updates?**
`VehicleService.recordOdometer()` calls `VehicleRepository.findByIdAndOrganizationIdForUpdate()`, which runs `SELECT ... FOR UPDATE` (`LockModeType.PESSIMISTIC_WRITE`). Two concurrent requests serialize on that single vehicle row lock: the second sees the first's updated `currentOdometerKm` and either advances monotonically or returns HTTP `400`.

**Q2. Why use pessimistic locking for odometer updates but optimistic locking for work orders?**
- Odometer updates are short, fast, single-row monotonic writes that can arrive concurrently from GPS/telemetry — blocking briefly avoids forcing retries.
- Work orders are edited by humans over minutes; holding a DB row lock while someone reads a form is impossible. JPA `@Version` (plus explicit `version` comparison in `WorkOrderService.checkVersion`) detects stale edits and returns HTTP `409 Conflict`.

**Q3. How do you prevent duplicate preventive maintenance work orders even if two schedulers run simultaneously?**
Two layers: first an application-level `existsByMaintenancePlanIdAndVehicleIdAndMaintenanceOccurrenceKeyAndStatusNot(...)` check, and second the authoritative PostgreSQL **partial unique index** `uq_wo_preventive_occurrence` on `(maintenance_plan_id, vehicle_id, maintenance_occurrence_key) WHERE maintenance_occurrence_key IS NOT NULL AND status <> 'CANCELLED'`.

**Q4. What are composite foreign keys in `V1__init_schema.sql` and why do they matter?**
`vehicles` defines `UNIQUE (id, organization_id)`, and `work_orders` references `FOREIGN KEY (vehicle_id, organization_id) REFERENCES vehicles(id, organization_id)`. Even a bug in service code cannot link Org A's work order to Org B's vehicle — PostgreSQL rejects the insert.

**Q5. What makes `WorkOrderService.complete()` atomic?**
Updating `work_orders`, inserting `maintenance_records`, updating `vehicles`, resetting `vehicle_maintenance_states`, writing `audit_logs`, and inserting `outbox_events` all happen inside one `@Transactional` method. If any step throws a runtime exception, every table rolls back together.

**Q6. Why use `TransactionSynchronization.afterCommit()` to evict the Redis dashboard cache?**
If you call `redis.delete(key)` *before* PostgreSQL commits, another thread could query the uncommitted old DB state and re-populate Redis with stale data. Evicting inside `afterCommit()` eliminates that race condition.

**Q7. Why use a partial index for `outbox_events`?**
99% of rows in `outbox_events` become `PUBLISHED` over time. Indexing `WHERE status = 'PENDING'` keeps the polling index tiny and fast regardless of historical event volume.

**Q8. Why `ddl-auto: validate` with Flyway?**
Flyway gives deterministic, version-controlled SQL migrations (including extensions like `pgvector`, HNSW indexes, partial unique indexes, and CHECK constraints that Hibernate cannot generate reliably).

**Q9. How does `processed_events` handle race conditions between two duplicate consumer threads?**
`ProcessedEventRepository.tryClaim()` executes `INSERT ... ON CONFLICT (event_id, consumer_name) DO NOTHING`. PostgreSQL's unique constraint guarantees atomically that exactly one thread gets row count `1` and all duplicates get `0`.

**Q10. How did you store vectors in PostgreSQL?**
`V2__pgvector_document_chunks.sql` enables the `vector` extension and stores `embedding vector(1536)` with an HNSW cosine-distance index (`vector_cosine_ops`) plus a B-tree index on `(organization_id, document_id)` for fast tenant-scoped pre-filtering.
