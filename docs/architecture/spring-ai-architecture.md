# Spring AI Architecture

FleetCare uses **Spring AI 1.1.8** with the **OpenAI-compatible starter** (`spring-ai-starter-model-openai`) so the provider can be switched strictly through environment variables (`SPRING_AI_OPENAI_BASE_URL`, `SPRING_AI_OPENAI_API_KEY`, `AI_CHAT_MODEL`, `AI_EMBEDDING_MODEL`).

## Exactly Two Focused AI Features
1. **Inspection Report Summarizer** (`InspectionSummarizerService`)
   - Uses Spring AI `ChatClient.create(chatModel).prompt().system(...).user(...).call().entity(RawAiSummary.class)`
   - Returns structured Java DTO: `summary`, `observations`, `suggestedMaintenanceCategory`, `prioritySuggestion`, `reviewRequired`
   - Normalizes enum-like fields defensively and **always forces `reviewRequired = true`** (AI never makes safety-critical decisions autonomously).
2. **RAG Maintenance Manual Assistant** (`DocumentIngestionService` + `RagAssistantService`)
   - Extracts PDF text page-by-page with Spring AI `PagePdfDocumentReader`
   - Generates embeddings via Spring AI `EmbeddingModel.embed(text)`
   - Stores & queries vectors in PostgreSQL `pgvector` via `DocumentChunkRepository`

## Resilience & Graceful Degradation
- Both `ChatModel` and `EmbeddingModel` are injected via `ObjectProvider<T>` so FleetCare starts and runs completely cleanly when `AI_ENABLED=false` or no API key is provided.
- Calls run inside `CompletableFuture.supplyAsync(...)` with `future.get(timeoutSeconds, TimeUnit.SECONDS)` (`fleetcare.ai.timeout-seconds`, default 30s).
- Timeouts or provider failures throw `ServiceUnavailableException` (HTTP `503`) and **never** block ordinary inspection submission or work-order workflows.
- Protected by `AiRateLimiterService` (10 requests/user/minute via Redis).
