# Module Architecture

FleetCare uses **package-by-feature** organization under `com.fleetcare`.

```mermaid
flowchart LR
    common["common<br/>(security, exception, audit, util)"]
    identity["identity<br/>(auth, JWT, refresh)"]
    org["organization<br/>(tenants, memberships)"]
    fleet["fleet<br/>(vehicles, odometer)"]
    maint["maintenance<br/>(plans, scheduler)"]
    wo["workorder<br/>(state machine, completion)"]
    tech["technician<br/>(roster, assignments)"]
    insp["inspection<br/>(reports, defects)"]
    doc["document<br/>(metadata, Local/S3)"]
    notif["notification<br/>(alerts)"]
    analytics["analytics<br/>(dashboard + Redis cache)"]
    ai["ai<br/>(summarizer, RAG, ingestion)"]
    msg["messaging<br/>(outbox, Kafka, idempotency)"]

    identity --> org
    identity --> common
    fleet --> common
    maint --> fleet
    maint --> wo
    maint --> msg
    wo --> fleet
    wo --> tech
    wo --> maint
    wo --> msg
    wo --> analytics
    insp --> fleet
    insp --> wo
    insp --> msg
    doc --> fleet
    doc --> msg
    msg --> notif
    msg --> analytics
    msg --> ai
    ai --> doc
    ai --> insp
    analytics --> fleet
    analytics --> wo
    analytics --> tech
    analytics --> maint
```

## Module Responsibilities
- **`common`**: `SecurityConfig`, `JwtAuthenticationFilter`, `JwtService`, `TenantContext`, `GlobalExceptionHandler`, `AuditService`, `PageResponse`.
- **`identity`**: `User`, `RefreshToken`, `AuthService`, `AuthController` (BCrypt, JWT access + rotating SHA-256 refresh tokens).
- **`organization`**: `Organization`, `OrgMembership`, `OrganizationService`, `OrganizationController`.
- **`fleet`**: `Vehicle`, `OdometerReading`, `VehicleService`, `VehicleController` (search, pagination, `PESSIMISTIC_WRITE` odometer lock).
- **`maintenance`**: `MaintenancePlan`, `VehicleMaintenanceState`, `MaintenanceDueCalculator`, `MaintenanceEngineService`, `MaintenanceScheduler`.
- **`workorder`**: `WorkOrder`, `WorkOrderPart`, `MaintenanceRecord`, `WorkOrderStateMachine`, `WorkOrderService`, `WorkOrderController`.
- **`technician`**: `Technician`, `WorkOrderAssignment`, `TechnicianService`, `TechnicianController`.
- **`inspection`**: `InspectionReport`, `InspectionDefect`, `InspectionService`, `InspectionController`.
- **`document`**: `Document`, `DocumentStorageProvider`, `LocalDocumentStorageProvider`, `S3DocumentStorageProvider`, `DocumentService`.
- **`notification`**: `Notification`, `NotificationRepository`, `NotificationService`, `NotificationController`.
- **`analytics`**: `DashboardCacheService`, `AnalyticsService`, `AnalyticsController`.
- **`ai`**: `AiFeatureProperties`, `AiRateLimiterService`, `InspectionSummarizerService`, `DocumentChunkRepository`, `DocumentIngestionService`, `RagAssistantService`, `AiController`.
- **`messaging`**: `DomainEventEnvelope`, `OutboxEvent`, `OutboxService`, `OutboxPublisher`, `KafkaConfig`, `IdempotentEventExecutor`, `FleetCareEventConsumers`.
