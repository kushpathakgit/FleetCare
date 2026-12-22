# RAG Pipeline (Multi-Tenant pgvector)

## Ingestion Pipeline
```mermaid
flowchart LR
    Upload["POST /api/v1/documents<br/>(MANUAL PDF)"]
    Store["Local FS / AWS S3"]
    Outbox["outbox_events<br/>DOCUMENT_UPLOADED"]
    Kafka["Kafka<br/>fleetcare.documents"]
    Consumer["FleetCareEventConsumers<br/>.onDocumentEvent()"]
    Extract["PagePdfDocumentReader<br/>(page-by-page text)"]
    Chunk["Sliding Window Chunker<br/>(1000 chars, 150 overlap)"]
    Embed["Spring AI EmbeddingModel"]
    PGV["pgvector document_chunks<br/>(organization_id, page_number)"]

    Upload --> Store
    Upload --> Outbox --> Kafka --> Consumer
    Consumer --> Extract --> Chunk --> Embed --> PGV
```

## Question-Answering Pipeline
```mermaid
flowchart LR
    Q["POST /api/v1/ai/assistant/ask"]
    RL["AiRateLimiterService<br/>(10 req/min/user)"]
    EmbQ["EmbeddingModel.embed(question)"]
    Search["DocumentChunkRepository<br/>WHERE organization_id = ?<br/>ORDER BY embedding <=> ?"]
    Check{"Chunks >=<br/>similarityThreshold?"}
    Refuse["Return insufficient<br/>evidence message"]
    LLM["ChatClient with<br/>strict citation prompt"]
    Resp["Answer + Sources<br/>(doc title, page, similarity)"]

    Q --> RL --> EmbQ --> Search --> Check
    Check -->|No| Refuse
    Check -->|Yes| LLM --> Resp
```

## Multi-Tenant Isolation Guarantee
Every similarity query executes:
```sql
SELECT c.document_id, d.title, d.original_filename, c.page_number, c.chunk_index, c.content,
       (1 - (c.embedding <=> ?::vector)) AS similarity
FROM document_chunks c
INNER JOIN documents d ON d.id = c.document_id AND d.organization_id = c.organization_id
WHERE c.organization_id = ?
  AND d.active = TRUE
  AND (1 - (c.embedding <=> ?::vector)) >= ?
ORDER BY c.embedding <=> ?::vector ASC
LIMIT ?
```
`organizationId` comes strictly from `TenantContext.currentOrgId()`. One organization can **never** retrieve chunks from another organization's manuals.

## Re-ingestion & Failure Handling
- Before inserting chunks, `chunkRepository.deleteByDocumentId(docId)` clears prior chunks, making retries idempotent.
- Corrupt or empty PDFs mark `documents.ingestion_status = FAILED` and record the message in `ingestion_error` without throwing an endless poison-pill crash.
