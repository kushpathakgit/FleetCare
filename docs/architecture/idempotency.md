# Consumer Idempotency

## Why It Matters
Kafka delivers messages **at least once**. If a consumer crashes *after* inserting a `Notification` row but *before* committing its Kafka offset, Kafka redelivers the same event.

## Implementation
- Table: `processed_events` with `CONSTRAINT uq_processed_event_consumer UNIQUE (event_id, consumer_name)`.
- Repository: `ProcessedEventRepository.tryClaim(...)`:
  ```sql
  INSERT INTO processed_events (id, event_id, consumer_name, event_type, processed_at)
  VALUES (gen_random_uuid(), :eventId, :consumerName, :eventType, NOW())
  ON CONFLICT (event_id, consumer_name) DO NOTHING
  ```
- Executor: `IdempotentEventExecutor.executeOnce(eventId, consumerName, eventType, action)`:
  Runs inside a single `@Transactional` boundary.
  - If `tryClaim` returns `0` → duplicate event detected, skip immediately.
  - If `tryClaim` returns `1` → run `action.run()` (e.g., save `Notification`).
  - If `action.run()` throws → the **entire transaction rolls back**, including the `processed_events` row, so Kafka retries will re-execute cleanly.

## Multiple Independent Consumers
Because the uniqueness key is `(event_id, consumer_name)`, two different consumers (`work-order-notification-consumer` and a future `audit-export-consumer`) can each process the exact same `event_id` independently.

## Honest Guarantee Statement
FleetCare achieves **at-least-once event delivery with idempotent database-side effects**. It does **not** claim distributed exactly-once semantics across external systems (e.g., S3 or OpenAI embedding APIs).
