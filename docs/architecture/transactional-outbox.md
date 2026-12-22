# Transactional Outbox Pattern

## Why It Is Needed
Without an outbox, calling `repository.save()` and `kafkaTemplate.send()` creates a **dual-write problem**:
- If the DB commits and Kafka fails → event is lost permanently.
- If Kafka succeeds and the DB rolls back → downstream consumers react to a ghost event.

## Implementation in FleetCare
- Entity: `com.fleetcare.messaging.outbox.OutboxEvent` (`outbox_events` table)
- Write path: `OutboxService.enqueue(...)` annotated with `@Transactional(propagation = Propagation.MANDATORY)` — guarantees it **must** execute inside the business transaction.
- Relay: `OutboxPublisher.pollAndPublish()` runs every 2 seconds, polling batches of 25 rows with:
  ```sql
  SELECT * FROM outbox_events
  WHERE status = 'PENDING' AND next_attempt_at <= :now
  ORDER BY created_at ASC
  LIMIT :limit
  FOR UPDATE SKIP LOCKED
  ```

```mermaid
sequenceDiagram
    participant Service as WorkOrderService
    participant DB as PostgreSQL
    participant Relay as OutboxPublisher
    participant Kafka as Apache Kafka

    Service->>DB: BEGIN TRANSACTION
    Service->>DB: UPDATE work_orders SET status='COMPLETED'
    Service->>DB: INSERT maintenance_records
    Service->>DB: INSERT outbox_events (status='PENDING')
    Service->>DB: COMMIT
    Note over DB: Atomic: all succeed or all roll back
    loop Every 2s
        Relay->>DB: SELECT ... FOR UPDATE SKIP LOCKED
        Relay->>Kafka: send(topic, key, payload).get(5s)
        alt Broker Ack
            Relay->>DB: UPDATE status='PUBLISHED', published_at=NOW()
        else Broker Down
            Relay->>DB: retry_count++, next_attempt_at=backoff
        end
    end
```

## Failure Handling & Recovery
- Backoff formula: `min(300s, 2^retryCount * 2s)`.
- After `maxRetries` (default `5`), status becomes `FAILED` and `last_error` is preserved for inspection/replay.
- Micrometer exposes `fleetcare.outbox.backlog` (gauge) and `fleetcare.outbox.events` (counter tagged `published|failed`).

## Known Trade-off
`OutboxPublisher.publishBatch()` holds the DB row lock while waiting up to 5 seconds for Kafka acknowledgment. At high throughput, a two-phase claim (`PENDING → CLAIMED`) or Debezium CDC avoids holding DB connections during broker latency. For FleetCare's scale, `SKIP LOCKED` keeps the code simple and readable.
