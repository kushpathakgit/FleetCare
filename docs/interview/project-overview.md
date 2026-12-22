# Project Overview (Interview Pitch)

## 60-Second Summary
"I built **FleetCare**, a multi-tenant fleet maintenance and operations SaaS platform using **Java 21, Spring Boot 3.5, PostgreSQL + pgvector, Redis, Apache Kafka, Spring AI, and React/TypeScript**. Companies use it to manage vehicles, monotonic odometer readings, preventive maintenance plans (time or mileage — whichever comes first), work orders with an enforced state machine, technician assignments, inspections, maintenance manuals, and operational analytics.

I designed it as a **modular monolith** with asynchronous event processing through Kafka. Every tenant-owned record is isolated at both the Spring Security/service layer and PostgreSQL composite foreign-key layer. Work-order completions and event publishing use the **Transactional Outbox Pattern** with `FOR UPDATE SKIP LOCKED`, consumers protect database side effects via **idempotency keys**, Redis handles org-scoped dashboard caching and AI rate limiting with graceful fail-open fallback, and Spring AI powers two focused features: an inspection summarizer and a tenant-isolated RAG manual assistant backed by pgvector."

## Questions I Should Be Able to Answer Before Putting This Project on My Resume
- [ ] Explain why you chose a modular monolith over microservices.
- [ ] Walk through how `TenantContext` + composite FKs stop cross-tenant access even if someone tampers with request payloads.
- [ ] Explain the difference between optimistic locking (`WorkOrder.@Version`) and pessimistic locking (`VehicleRepository.findByIdAndOrganizationIdForUpdate`) and why you used each where you did.
- [ ] Trace the exact Transactional Outbox flow from `WorkOrderService.complete()` to `FleetCareEventConsumers.onWorkOrderEvent()`.
- [ ] Explain why FleetCare provides *at-least-once delivery + idempotent DB effects* rather than claiming "exactly-once across Kafka."
- [ ] Explain what happens if Redis goes down, Kafka goes down, or the LLM provider times out.
- [ ] Explain how RAG retrieval enforces tenant isolation in SQL and why the assistant refuses to answer when chunks fall below the similarity threshold.
- [ ] Be honest about limitations: single-node KRaft Kafka in Docker Compose, fixed-window rate limiter vs sliding-window/token-bucket, and no live AWS deployment yet.
