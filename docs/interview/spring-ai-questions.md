# Spring AI & RAG Interview Questions (9 Q&A)

**Q1. Why inject `ObjectProvider<ChatModel>` and `ObjectProvider<EmbeddingModel>` instead of direct constructor injection?**
So FleetCare boots cleanly even when `AI_ENABLED=false` or no LLM API key is configured. Missing AI configuration only affects `/api/v1/ai/**` (returning HTTP `503 Service Unavailable`) and never blocks core fleet operations.

**Q2. How does the inspection summarizer return structured Java DTOs?**
`InspectionSummarizerService.summarize()` calls Spring AI's `ChatClient.create(chatModel).prompt().system(SYSTEM_PROMPT).user(...).call().entity(RawAiSummary.class)`. Then `validateAndNormalize()` sanitizes category/priority enums and **hardcodes `reviewRequired = true`**.

**Q3. Why is `reviewRequired` hardcoded to `true`?**
In fleet safety, an LLM hallucination or misclassified brake failure cannot automatically approve a vehicle or bypass a technician. Human-in-the-loop confirmation is mandatory.

**Q4. Walk through the RAG ingestion pipeline.**
PDF manual uploaded (`MANUAL` + `application/pdf`) → stored in Local FS/S3 → `DOCUMENT_UPLOADED` written to outbox → Kafka → `FleetCareEventConsumers.onDocumentEvent()` → `DocumentIngestionService.ingestDocument()`:
1. Extracts text per page using Spring AI `PagePdfDocumentReader`.
2. Splits pages into 1000-character chunks with 150-character overlap (preserving `pageNumber`).
3. Deletes previous chunks for idempotency.
4. Calls `EmbeddingModel.embed(content)` and stores `vector(1536)` in `document_chunks`.

**Q5. How do you prevent cross-tenant data leakage in RAG?**
`DocumentChunkRepository.findSimilarChunks()` enforces `WHERE c.organization_id = ? AND d.active = TRUE` inside SQL before ordering by cosine distance `c.embedding <=> ?::vector`, using `TenantContext.currentOrgId()`.

**Q6. What happens if a user asks a question not covered by any uploaded manual?**
First, if no chunk scores `>= similarityThreshold` (`0.35`), `RagAssistantService` immediately returns `INSUFFICIENT_EVIDENCE_MESSAGE` **without calling the LLM** (saving tokens & preventing hallucination). Second, the system prompt explicitly instructs the model to refuse if the retrieved excerpts lack the answer.

**Q7. How do you handle corrupt PDFs during ingestion?**
`DocumentIngestionService` catches extraction/parsing exceptions, marks `documents.ingestion_status = FAILED`, saves a truncated error string in `ingestion_error`, and returns cleanly without crashing the Kafka consumer loop.

**Q8. How do you handle LLM timeouts?**
Both `InspectionSummarizerService` and `RagAssistantService` run the Spring AI call inside `CompletableFuture.supplyAsync(...)` and wait with `.get(properties.getTimeoutSeconds(), TimeUnit.SECONDS)`, converting `TimeoutException` into HTTP `503`.

**Q9. Can FleetCare switch LLM providers without code changes?**
Yes — `spring-ai-starter-model-openai` speaks the OpenAI-compatible protocol, so setting `SPRING_AI_OPENAI_BASE_URL`, `SPRING_AI_OPENAI_API_KEY`, `AI_CHAT_MODEL`, and `AI_EMBEDDING_MODEL` switches between OpenAI, Groq, Gemini OpenAI-compat, or local Ollama. (Note: embedding dimension must match `document_chunks.embedding vector(1536)` or require a migration.)
