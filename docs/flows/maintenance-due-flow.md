# Maintenance Due Flow

Triggered either hourly by `MaintenanceScheduler.runScheduledChecks()` or manually via `POST /api/v1/maintenance/check`.

1. Loads active `MaintenancePlan` records for the organization.
2. Resolves target vehicles (either a single `vehicleId`, a `category`, or all non-decommissioned vehicles for `GENERAL`/`ALL`).
3. Loads or initializes `VehicleMaintenanceState` for `(vehicleId, planId)`.
4. Calls `MaintenanceDueCalculator.evaluate(...)` comparing both time and mileage intervals.
5. Saves updated `nextDueDate`, `nextDueKm`, and `status`.
6. When status is `DUE` or `OVERDUE`:
   - Computes stable `occurrenceKey`.
   - Calls `workOrderService.createInternal(...)` with `WorkOrderSourceType.PREVENTIVE`.
   - Duplicate attempts throw `ConflictException` and are counted under `duplicateWorkOrdersSkipped`.
   - If status transitioned, enqueues `MAINTENANCE_DUE` event into `outbox_events` (`fleetcare.maintenance`).
