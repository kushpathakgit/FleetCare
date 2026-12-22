# Redis Design

## 1. Use Case A — Dashboard Metrics Caching
- **Class:** `com.fleetcare.analytics.DashboardCacheService`
- **Key pattern:** `fleetcare:dashboard:{organizationId}:monthly`
- **TTL:** 60 seconds (`fleetcare.redis.dashboard-cache-ttl-seconds`)
- **Tenant Isolation:** Organization ID is embedded directly in the key, preventing any cross-tenant cache bleed.
- **Invalidation:**
  1. **After DB Commit:** `WorkOrderService.evictDashboardAfterCommit(orgId)` uses `TransactionSynchronization.afterCommit()` so cached metrics are never evicted before commit (avoiding stale re-population races).
  2. **Async Event Consumer:** `FleetCareEventConsumers.handleWorkOrderEvent` and `handleMaintenanceEvent` also evict on `WORK_ORDER_CREATED`, `WORK_ORDER_COMPLETED`, and `MAINTENANCE_DUE`.
- **Observability:** Micrometer counter `fleetcare.cache.dashboard` tagged with `result=hit|miss|error`.

## 2. Use Case B — AI Endpoint Rate Limiting
- **Class:** `com.fleetcare.ai.service.AiRateLimiterService`
- **Key pattern:** `fleetcare:ratelimit:ai:{userId}:{epochMinute}`
- **Algorithm:** Fixed-window counter via atomic Redis `INCR` + `EXPIRE 65s` on first increment.
- **Limit:** 10 requests per user per minute (`fleetcare.ai.rate-limit-per-minute`). Exceeding throws `RateLimitExceededException` → HTTP `429 Too Many Requests`.

## 3. Behavior When Redis Is Unavailable
- **Core rule:** Redis is **never** the source of truth for business records.
- **Dashboard cache:** Catches connection/serialization exceptions, increments `result=error`, logs a warning, and transparently falls back to PostgreSQL.
- **AI rate limiter:** Fails open with a warning log so legitimate users aren't blocked by a transient Redis outage. (Trade-off: during a Redis outage, LLM cost protection temporarily relies on upstream provider limits.)
