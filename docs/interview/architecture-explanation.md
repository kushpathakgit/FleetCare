# Architecture Explanation

## Why Each Technology Was Chosen (and Alternatives Considered)
| Technology | Why Chosen | Alternative Considered |
|---|---|---|
| **Modular Monolith (Spring Boot)** | Real ACID transactions across modules, simple deployment & debugging, easy package extraction later | Microservices (rejected: unnecessary network complexity & distributed transactions for a single team) |
| **PostgreSQL 16 + pgvector** | Strong ACID guarantees, partial unique indexes, `SKIP LOCKED`, JSONB, plus vector search without adding another database | Separate Pinecone/Qdrant (rejected: extra operational cost & harder tenant joins) |
| **Flyway** | Versioned, repeatable SQL migrations; Hibernate set to `ddl-auto: validate` | `ddl-auto: update` (rejected: unsafe for production) |
| **Redis 7.4** | Sub-millisecond dashboard caching & atomic `INCR` rate limiting | In-memory Caffeine cache (rejected: doesn't share state across multiple backend replicas) |
| **Apache Kafka 3.9 (KRaft)** | Durable async event log, replayability, consumer groups, DLT support, no ZooKeeper | RabbitMQ (good alternative for pure task queues; Kafka fits domain event streaming better) |
| **Spring AI 1.1.8** | Clean `ChatClient`, `EmbeddingModel`, and `PagePdfDocumentReader` abstractions with env-driven provider switching | Raw REST calls to OpenAI (rejected: boilerplate, harder provider swapping) |
| **S3 / Local FS abstraction** | Keeps large PDFs out of PostgreSQL; presigned URLs offload bandwidth in prod | PostgreSQL `BYTEA` / LOBs (rejected: bloats DB size & backups) |
