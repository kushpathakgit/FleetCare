# Java, Spring Boot & Security Interview Questions (14 Q&A)

**Q1. How does FleetCare enforce multi-tenant isolation?**
Every JWT contains `orgId`, but we never trust a client-supplied org ID from headers or bodies. `JwtAuthenticationFilter` validates the token AND queries `OrgMembershipRepository.findByOrganizationIdAndUserIdAndActiveTrue(orgId, userId)` to verify live membership and derive the authoritative role. Services pull `TenantContext.currentOrgId()`, every repository method filters by `organizationId`, and PostgreSQL enforces composite foreign keys like `FOREIGN KEY (vehicle_id, organization_id) REFERENCES vehicles(id, organization_id)`.
*Follow-up: Why return 404 instead of 403 when Org B requests Org A's vehicle ID?* To avoid leaking whether a resource UUID exists in another tenant.

**Q2. How are refresh tokens stored and rotated?**
`AuthService.issueTokens()` generates a 48-byte `SecureRandom` opaque token, returns the raw value once, and stores only its **SHA-256 hash** (`AuthService.sha256`) in `refresh_tokens`. On `/api/v1/auth/refresh`, the old row is marked `revoked = true` and a new token pair is issued. Replaying an old refresh token returns `401 Unauthorized`.

**Q3. What happens immediately if a user's membership is deactivated?**
Even if their 15-minute access JWT is still unexpired, `JwtAuthenticationFilter` checks `findByOrganizationIdAndUserIdAndActiveTrue()` on every request. The filter leaves `SecurityContextHolder` empty, so Spring Security rejects the request with `401 Unauthorized`.

**Q4. Why did you disable `spring.jpa.open-in-view`?**
With `open-in-view: false`, Hibernate releases the JDBC connection as soon as the `@Transactional` service method exits rather than holding it open during JSON serialization or controller rendering — preventing connection-pool exhaustion under load.

**Q5. How do you handle exceptions consistently across controllers?**
`GlobalExceptionHandler` (`@RestControllerAdvice`) maps domain exceptions to structured `ApiError` responses with exact HTTP codes: `ResourceNotFoundException → 404`, `ConflictException → 409`, `ObjectOptimisticLockingFailureException → 409`, `DataIntegrityViolationException → 409`, `BadRequestException → 400`, `RateLimitExceededException → 429`, `ServiceUnavailableException → 503`.

**Q6. How do you prevent arbitrary work order status changes?**
`WorkOrderStateMachine` holds an `EnumMap<WorkOrderStatus, Set<WorkOrderStatus>>` defining valid transitions (`CREATED → TRIAGED → ASSIGNED → IN_PROGRESS ↔ WAITING_FOR_PARTS → COMPLETED`, plus `CANCELLED` from early states). Invalid jumps throw `ConflictException` (HTTP `409`).

**Q7. Why use DTOs instead of returning JPA entities?**
Exposing entities risks leaking internal columns (e.g., `passwordHash`, `storageKey`), triggering lazy-loading serialization errors (especially with `open-in-view: false`), and breaking API contracts whenever schema changes.

**Q8. How does role-based access control work?**
`SecurityConfig` enables `@EnableMethodSecurity`. Endpoints declare `@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")` (for example, technicians cannot create/delete vehicles or manage org members, returning `403 Forbidden`).

**Q9. How did you avoid SQL injection in dynamic vehicle search?**
`VehicleService.search()` uses JPA Criteria API (`Specification<Vehicle>`) with typed predicates and parameterized `cb.like(...)`, and `VehicleController` whitelists `sortBy` against `ALLOWED_SORT_FIELDS`.

**Q10. How did you handle N+1 queries on work order listing?**
`WorkOrderService.search()` collects unique `vehicleId` and `assignedTechnicianId` values from the page and fetches them in two bulk `findAllById(ids)` calls (filtered by `organizationId`), avoiding per-row queries.

**Q11. Why does `OutboxService.enqueue()` use `Propagation.MANDATORY`?**
It guarantees at runtime that no developer can accidentally call `enqueue()` outside an active database transaction — enforcing atomicity between business state changes and outbox insertion.

**Q12. How does structured logging work without leaking sensitive data?**
`logback-spring.xml` uses `LogstashEncoder` in `prod` profile including MDC keys `traceId`, `orgId`, and `userId`. We never log passwords, JWTs, refresh tokens, or API keys.

**Q13. Why Java 21 records for DTOs and event envelopes?**
Records (`AuthDtos.*`, `FleetDtos.*`, `DomainEventEnvelope`) are immutable, concise, work cleanly with Jackson and Bean Validation, and eliminate boilerplate getters/equals/hashCode.

**Q14. What does `spring.lifecycle.timeout-per-shutdown-phase: 20s` with `server.shutdown: graceful` do?**
On SIGTERM (e.g. Docker container redeploy), Spring stops accepting new HTTP requests and waits up to 20s for in-flight requests to finish cleanly instead of dropping connections mid-transaction.
