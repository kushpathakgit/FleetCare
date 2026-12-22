# FleetCare System Architecture

## 1. Architectural Style
FleetCare is a **modular monolith** built on Java 21 and Spring Boot 3.5.16, paired with **asynchronous event-driven processing** via Apache Kafka (KRaft mode).

### Why Modular Monolith (instead of Microservices)?
- Single deployable artifact simplifies local development, transactions, debugging, and AWS EC2 deployment.
- Strong module boundaries via package-by-feature allow future extraction if scale ever demands it.
- Real ACID transactions spanning work orders, maintenance records, vehicles, and `outbox_events` without 2PC or distributed sagas.

## 2. High-Level Architecture Diagram

```mermaid
flowchart TB
    Client["React + TypeScript SPA<br/>(Vite / Nginx)"]
    Caddy["Caddy Reverse Proxy<br/>(Prod HTTPS)"]
    API["FleetCare Backend<br/>(Spring Boot 3.5.16 / Java 21)"]
    PG["PostgreSQL 16 + pgvector<br/>(Source of Truth + Vectors)"]
    Redis["Redis 7.4<br/>(Dashboard Cache + AI Rate Limit)"]
    Kafka["Apache Kafka 3.9 (KRaft)<br/>(Topics + DLTs)"]
    Storage["Object Storage<br/>(Local Dev / AWS S3)"]
    LLM["OpenAI-Compatible LLM API<br/>(Optional / Configurable)"]
    Prom["Prometheus"]
    Graf["Grafana"]

    Client --> Caddy --> API
    Client -.->|Dev| API
    API -->|JPA / Flyway / JdbcTemplate| PG
    API -->|Cache & Rate Limit| Redis
    API -->|Outbox Relay| Kafka
    Kafka -->|Idempotent Consumers| API
    API -->|Uploads / Presigned URLs| Storage
    API -->|ChatClient / EmbeddingModel| LLM
    Prom -->|Scrape /actuator/prometheus| API
    Graf --> Prom
```

## 3. Core Engineering Components
| Component | Purpose | Failure Behavior |
|---|---|---|
| PostgreSQL 16 + pgvector | Primary relational store, outbox, idempotency, vector embeddings | Core failure (readiness probe reports DOWN) |
| Redis 7.4 | Dashboard cache (60s TTL) & AI rate limiting (10 req/min) | **Fail open:** logs warning, queries PostgreSQL directly |
| Apache Kafka 3.9 | Async notifications, cache invalidation, PDF ingestion | Outbox retains `PENDING` events with exponential backoff until broker recovers |
| AWS S3 / Local FS | Binary storage for PDFs/reports (never stored in Postgres) | Clear error on upload/download; metadata remains intact |
| Spring AI | Inspection summarizer & RAG manual assistant | Timeout/unconfigured returns HTTP 503; never blocks inspections or work orders |
