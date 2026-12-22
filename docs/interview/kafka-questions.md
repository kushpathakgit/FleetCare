# Kafka, Outbox & Idempotency Interview Questions (10 Q&A)

**Q1. Walk through how Kafka is implemented in FleetCare.**
1. Business methods (`WorkOrderService.createInternal/complete`, `MaintenanceEngineService.runCheckForOrganization`, `InspectionService.submit`, `DocumentService.upload/confirmUpload`) call `OutboxService.enqueue(...)` inside the PostgreSQL transaction (`Propagation.MANDATORY`).
2. `OutboxService` serializes a `DomainEventEnvelope` JSON payload with a random `eventId` and message key `{orgId}:{aggregateId}` into `outbox_events` (`status = 'PENDING'`).
3. Every 2s, `OutboxPublisher.pollAndPublish()` queries up to 25 pending rows using `FOR UPDATE SKIP LOCKED` and sends them via `KafkaTemplate` (`acks=all`, `enable.idempotence=true`) to `fleetcare.work-orders`, `fleetcare.maintenance`, or `fleetcare.documents`.
4. On broker ack, the row becomes `PUBLISHED`. On failure, `retry_count` increments with exponential backoff (`2^retry * 2s`, capped at 300s) up to `maxRetries = 5` before marking `FAILED`.
5. Consumers in `FleetCareEventConsumers` parse the event and execute inside `IdempotentEventExecutor.executeOnce(...)`, which atomically inserts `(event_id, consumer_name)` into `processed_events` (`ON CONFLICT DO NOTHING`) in the same DB transaction as saving `Notification` rows or evicting cache.

**Q2. What happens if Kafka goes down for 10 minutes?**
Core HTTP APIs (registering vehicles, completing work orders, submitting inspections) keep succeeding 100% because they only write to PostgreSQL `outbox_events`. `OutboxPublisher` logs warnings and backs off pending rows. When Kafka returns, pending events drain automatically on subsequent polling cycles without data loss.

**Q3. Why use `FOR UPDATE SKIP LOCKED` in `OutboxEventRepository`?**
If two backend instances run `OutboxPublisher` at the same time, standard `SELECT` would pick up and publish the same rows twice. `FOR UPDATE SKIP LOCKED` lets Instance B skip rows currently locked by Instance A and process the next batch in parallel without blocking.

**Q4. Do you have exactly-once processing across the whole system?**
No — **never claim that carelessly.** Kafka delivery is **at-least-once**, and our idempotency table guarantees **idempotent database-side effects**. For example, if a publisher dies after Kafka ack but before committing `status = 'PUBLISHED'`, Kafka gets a duplicate; the consumer catches it via `processed_events`.

**Q5. What happens when a consumer throws an exception repeatedly?**
`KafkaConfig.kafkaErrorHandler()` uses `DefaultErrorHandler` with `FixedBackOff(2000ms, 3 attempts)`. After 3 retries, `DeadLetterPublishingRecoverer` sends the poison record to `<topic>.DLT` (`fleetcare.work-orders.DLT`, `fleetcare.maintenance.DLT`, or `fleetcare.documents.DLT`) and logs metadata for debugging/replay.

**Q6. Why did you choose `{organizationId}:{aggregateId}` as the Kafka message key?**
Kafka hashes the message key to select a partition. Keeping all events for the same work order on the same partition guarantees ordering (`WORK_ORDER_CREATED` before `WORK_ORDER_COMPLETED`).

**Q7. Why disable `enable-auto-commit` on consumers?**
Auto-committing offsets on a timer can mark a message consumed even before the DB transaction finishes or if it fails. With `enable-auto-commit: false` and `ack-mode: record`, offsets commit only after processing completes.

**Q8. Why does `processed_events` fail atomically with `notificationRepository.save()`?**
Both execute inside `IdempotentEventExecutor.executeOnce()` (`@Transactional`). If saving the notification fails, PostgreSQL rolls back the `processed_events` claim row too, allowing retries to succeed.

**Q9. What alternative to polling outbox exists?**
**Change Data Capture (CDC)** with Debezium reading PostgreSQL's WAL eliminates the 2-second poll delay and row-locking overhead, at the cost of operating Kafka Connect + Debezium.

**Q10. How do you monitor outbox health?**
`OutboxPublisher` exposes `fleetcare.outbox.backlog` (gauge of `PENDING` rows) and `fleetcare.outbox.events{outcome="published|failed"}` (counter) to Prometheus and Grafana.
