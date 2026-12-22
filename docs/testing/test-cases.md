# Critical Test Cases Matrix

| # | Critical Scenario | Test Class / Method | Expected Outcome |
|---:|---|---|---|
| 1 | Cross-organization data access denied | `FleetCareIntegrationTest.enforcesCrossTenantIsolationAndRoleBasedAccess` | Org B gets `404` on Org A vehicle GET/DELETE |
| 2 | Invalid work order transitions rejected | `WorkOrderStateMachineTest` + `FleetCareIntegrationTest` | `409 Conflict` |
| 3 | Duplicate preventive work orders prevented | `FleetCareIntegrationTest.preventsDuplicatePreventiveWorkOrdersAndHandlesConcurrentOdometerUpdates` | 1st run creates 1, 2nd run skips 1 |
| 4 | Concurrent odometer updates do not corrupt data | `FleetCareIntegrationTest` (5 threads racing via `CountDownLatch`) | Final odometer equals max (`14000`), only `201`/`400` returned |
| 5 | Duplicate Kafka events do not duplicate DB effects | `FleetCareIntegrationTest` (`IdempotentEventExecutor` same `eventId`) | 1st returns `true`, 2nd returns `false`, only 1 notification row |
| 6 | Kafka unavailable and later recovery | `OutboxPublisherResilienceTest.recordsBackoffOnKafkaOutageAndPublishesOnRecovery` | Stays `PENDING` with backoff, becomes `PUBLISHED` on recovery |
| 7 | Redis unavailable behavior | `AiAndRedisResilienceTest` (rate limiter + cache) | Fails open, logs warning, core workflows continue |
| 8 | AI provider timeout | `AiAndRedisResilienceTest.summarizerHandlesProviderTimeout` | Throws `ServiceUnavailableException` (HTTP `503`) |
| 9 | Invalid PDF ingestion | `FleetCareIntegrationTest.handlesInvalidPdfIngestionGracefullyAndRefreshesTokens` | Marks `ingestionStatus=FAILED`, stores `ingestionError` |
| 10 | Expired JWT | `JwtServiceTest.rejectsExpiredJwt` + `FleetCareIntegrationTest` | `JwtException` / HTTP `401 Unauthorized` |
| 11 | Unauthorized role access | `FleetCareIntegrationTest` (`TECHNICIAN` creating vehicle) | HTTP `403 Forbidden` |
| 12 | Concurrent work-order updates | `FleetCareIntegrationTest` (stale `version`) | HTTP `409 Conflict` |
