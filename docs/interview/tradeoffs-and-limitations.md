# Trade-offs and Honest Limitations

Good engineers can articulate *what they would change at 100× scale*. Here are the real trade-offs in FleetCare:

1. **Outbox relay holds DB lock during Kafka ack:** `OutboxPublisher.publishBatch()` runs `kafkaTemplate.send(...).get(5s)` inside the transaction holding `FOR UPDATE SKIP LOCKED`. At high volume, a two-phase claim (`PENDING → CLAIMED`) or Debezium CDC avoids tying up HikariCP connections during broker hiccups.
2. **Single-node Kafka KRaft in Docker Compose:** Great for local development and small single-EC2 SaaS workloads; production high availability requires a 3-broker cluster (or AWS MSK) with replication factor 3 and `min.insync.replicas=2`.
3. **Fixed-window Redis rate limiter:** Simple and atomic (`INCR` + `EXPIRE`), but allows brief 2× bursts across minute boundaries. A sliding-window log or Lua token bucket is stricter.
4. **AI rate limiter fails open when Redis is down:** Keeps FleetCare available during Redis outages, at the cost of temporarily relying on upstream LLM provider limits for cost control.
5. **Sequential PDF embedding calls:** `DocumentIngestionService` embeds chunks one-by-one inside a `@Transactional` method. For 500-page manuals, batching embeddings (`embeddingModel.embed(List<String>)`) and moving HTTP embedding calls outside the DB transaction would be much faster and avoid holding DB connections.
6. **pgvector fixed at 1536 dimensions:** Matches OpenAI `text-embedding-3-small`. Switching to a 768-dim model (e.g. Ollama `nomic-embed-text`) requires updating the `vector(...)` column via a new Flyway migration.
7. **Live AWS deployment not yet executed:** All AWS EC2/ECR/S3/Caddy/backup configs are ready in the repo, but require user-owned AWS credentials and domain DNS to deploy live.
