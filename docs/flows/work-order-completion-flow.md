# Work Order Completion Flow

Endpoint: `POST /api/v1/work-orders/{id}/complete` → `WorkOrderService.complete()`

Everything executes inside a **single PostgreSQL `@Transactional` boundary**:
1. Load work order scoped by `TenantContext.currentOrgId()`.
2. Verify optimistic locking (`version` check + JPA `@Version`).
3. Validate transition `IN_PROGRESS → COMPLETED` via `WorkOrderStateMachine`.
4. Lock the vehicle row (`findByIdAndOrganizationIdForUpdate`) and validate `completionOdometer >= vehicle.currentOdometerKm`.
5. Compute total cost (caller-supplied `actualCost` or sum of `work_order_parts`).
6. Update `work_orders`: `status=COMPLETED`, `completedAt`, `odometerAtCompletionKm`, `actualCost`, `repairNotes`.
7. Insert immutable `maintenance_records` row.
8. Update `vehicles`: `currentOdometerKm`, `lastServiceDate`, `lastServiceKm`, and return `IN_MAINTENANCE → ACTIVE`.
9. If linked to a `maintenance_plan_id`, reset `vehicle_maintenance_states` to `OK` and compute next due date/km.
10. Call `OutboxService.enqueue(...)` (`Propagation.MANDATORY`) to insert `WORK_ORDER_COMPLETED` into `outbox_events`.
11. Insert `WORK_ORDER_COMPLETED` into `audit_logs`.
12. Register `TransactionSynchronization.afterCommit()` to evict `fleetcare:dashboard:{orgId}:monthly` from Redis.

After commit: `OutboxPublisher` publishes to `fleetcare.work-orders` → `FleetCareEventConsumers.onWorkOrderEvent()` creates an idempotent `Notification` and re-evicts dashboard cache.
