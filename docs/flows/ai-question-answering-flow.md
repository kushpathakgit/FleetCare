# AI Question-Answering Flow (RAG)

1. Client sends `POST /api/v1/ai/assistant/ask` with `{ "question": "..." }`.
2. `AiController.askAssistant()` extracts `userId` and `orgId` from `TenantContext`.
3. `AiRateLimiterService.checkLimit(userId)` increments Redis counter `fleetcare:ratelimit:ai:{userId}:{epochMinute}` (limit: 10 req/min → HTTP `429`).
4. `RagAssistantService.ask(orgId, question)`:
   - Verifies provider configured (`AI_ENABLED=true` + API key). Otherwise throws HTTP `503`.
   - Embeds the question using Spring AI `EmbeddingModel.embed(question)`.
   - Queries `DocumentChunkRepository.findSimilarChunks(orgId, vector, topK=5, threshold=0.35)`.
   - If no chunks meet the similarity threshold, returns `INSUFFICIENT_EVIDENCE_MESSAGE` with `sufficientEvidence=false` and **does not invoke the LLM**.
   - Builds grounded context tagged with `[Source: title | File: filename | Page: N]`.
   - Calls `ChatClient` under timeout guard (`30s`).
   - Returns `RagAnswer(answer, sufficientEvidence, sources[])` containing document ID, title, filename, page number, and cosine similarity.
