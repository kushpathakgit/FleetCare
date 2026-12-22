# Kafka Architecture

FleetCare runs **Apache Kafka 3.9.0 in KRaft mode** (no ZooKeeper required).

## Topics & Dead Letter Topics
Configured in `com.fleetcare.messaging.producer.KafkaConfig`:

| Topic | Partitions | Events | Consumer Group | DLT |
|---|---:|---|---|---|
| `fleetcare.work-orders` | 3 | `WORK_ORDER_CREATED`, `WORK_ORDER_COMPLETED` | `fleetcare-notifications` | `fleetcare.work-orders.DLT` |
| `fleetcare.maintenance` | 3 | `MAINTENANCE_DUE`, `INSPECTION_SUBMITTED` | `fleetcare-maintenance` | `fleetcare.maintenance.DLT` |
| `fleetcare.documents` | 3 | `DOCUMENT_UPLOADED` | `fleetcare-ingestion` | `fleetcare.documents.DLT` |

## Partitioning Strategy
`OutboxService` sets the Kafka message key to `"{organizationId}:{aggregateId}"`.
All events for the same aggregate (e.g. a work order's `CREATED` and `COMPLETED` events) land on the **same partition**, preserving per-aggregate ordering.

## Delivery Semantics
- Producer uses `acks=all` and `enable.idempotence=true`.
- Consumers disable auto-commit (`enable-auto-commit: false`, `ack-mode: record`).
- Overall guarantee: **at-least-once delivery** + **idempotent database side effects**. (FleetCare does *not* claim end-to-end exactly-once across external APIs like LLM providers.)

## Retry & Dead Letter Handling
`KafkaConfig.kafkaErrorHandler` configures `DefaultErrorHandler` with `FixedBackOff(2000ms, 3 attempts)`. After 3 failed retries, `DeadLetterPublishingRecoverer` routes the poison record to `<topic>.DLT` and logs topic, partition, offset, and key.
