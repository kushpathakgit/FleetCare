# Redis Interview Questions (7 Q&A)

**Q1. What exact use cases does Redis solve in FleetCare?**
1. Organization-scoped dashboard caching (`fleetcare:dashboard:{orgId}:monthly`, 60s TTL).
2. AI endpoint fixed-window rate limiting (`fleetcare:ratelimit:ai:{userId}:{epochMinute}`, 10 req/min).

**Q2. How do you prevent one tenant from seeing another tenant's cached dashboard?**
The `organizationId` derived from `TenantContext.currentOrgId()` is part of the Redis key format (`DashboardCacheService.keyFor(orgId)`).

**Q3. Why 60s TTL *plus* event-driven invalidation?**
Invalidation keeps the dashboard fresh right after work orders change (`afterCommit` + Kafka consumer), while the 60s TTL bounds staleness even if an invalidation call fails during a transient network blip.

**Q4. What happens if Redis crashes?**
FleetCare **fails open**:
- `DashboardCacheService` catches Redis exceptions, increments `fleetcare.cache.dashboard{result="error"}`, logs a warning, and queries PostgreSQL directly.
- `AiRateLimiterService` catches Redis exceptions, logs a warning, and allows requests through so core workflows never stop.

**Q5. Why not store work orders or refresh tokens in Redis?**
Redis is volatile/in-memory cache, not our system of record. Business-critical state and refresh token revocations stay in PostgreSQL for ACID durability.

**Q6. Explain a limitation of your fixed-window rate limiter.**
A user can send 10 requests at `00:59` and 10 more at `01:01` (20 requests in 2 seconds across a minute boundary). A sliding-window log or Redis Lua token bucket fixes that burst edge case.

**Q7. How do you observe Redis cache effectiveness in production?**
`DashboardCacheService` registers Micrometer counters `fleetcare.cache.dashboard` tagged `result=hit|miss|error`, scraped by Prometheus and displayed on Grafana.
