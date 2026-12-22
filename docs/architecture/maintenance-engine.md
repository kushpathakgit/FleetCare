# Preventive Maintenance Engine

## Core Classes
- `MaintenancePlan` — Defines rule (`interval_km`, `interval_months`, `category` or specific `vehicle_id`, `priority`).
- `VehicleMaintenanceState` — Tracks per `(vehicle_id, maintenance_plan_id)` state (`last_completed_date`, `last_completed_km`, `next_due_date`, `next_due_km`, `status`).
- `MaintenanceDueCalculator` — Pure stateless calculation engine ("whichever comes first").
- `MaintenanceEngineService` — Runs evaluations per org, updates states, creates preventive work orders, emits `MAINTENANCE_DUE` outbox events.
- `MaintenanceScheduler` — Hourly Spring `@Scheduled` runner (`fleetcare.maintenance.cron`).

## Calculation Rule
For both time and mileage dimensions:
- **Date trigger:** `OVERDUE` if `today > nextDueDate`, `DUE` if equal, `UPCOMING` if within `14` days.
- **Mileage trigger:** `OVERDUE` if `currentKm > nextDueKm`, `DUE` if equal, `UPCOMING` if within `1000 km`.
- **Combined status:** most severe wins (`OVERDUE > DUE > UPCOMING > OK`).

## Duplicate Work Order Prevention (Two Layers)
1. **Service check:** `workOrderRepository.existsByMaintenancePlanIdAndVehicleIdAndMaintenanceOccurrenceKeyAndStatusNot(...)` skips creating a duplicate active work order for the same `occurrenceKey` (`"{nextDueDate}|{nextDueKm}|{DUE|OVERDUE}"`).
2. **Database constraint (authoritative under concurrency):**
   ```sql
   CREATE UNIQUE INDEX uq_wo_preventive_occurrence
       ON work_orders (maintenance_plan_id, vehicle_id, maintenance_occurrence_key)
       WHERE maintenance_occurrence_key IS NOT NULL AND status <> 'CANCELLED';
   ```
When a preventive work order is completed (`WorkOrderService.complete`), `VehicleMaintenanceState` resets to `OK` and advances `nextDueDate` / `nextDueKm` from the completion date/odometer.
