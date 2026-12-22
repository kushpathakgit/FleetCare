# Vehicle Registration & Odometer Flow

## Register Vehicle
`POST /api/v1/vehicles` → `VehicleController.create()` → `VehicleService.create()`
1. Role check (`SUPER_ADMIN`, `FLEET_ADMIN`, or `FLEET_MANAGER`).
2. Derives `orgId = TenantContext.currentOrgId()` (ignores any client-supplied org ID).
3. Verifies per-tenant uniqueness of `vin` and `registration_number` (backed by DB unique constraints `uq_vehicles_org_vin` and `uq_vehicles_org_reg`).
4. Saves `Vehicle` and optional initial `OdometerReading`.
5. Records `VEHICLE_CREATED` audit log entry.

## Concurrent Odometer Update
`POST /api/v1/vehicles/{id}/odometer` → `VehicleService.recordOdometer()`
1. Executes `SELECT v FROM Vehicle v WHERE v.id = :id AND v.organizationId = :orgId FOR UPDATE` (`@Lock(LockModeType.PESSIMISTIC_WRITE)`).
2. Compares `request.readingKm >= vehicle.currentOdometerKm`; rejects decreasing values with HTTP `400 Bad Request`.
3. Updates `vehicle.currentOdometerKm` and appends immutable `OdometerReading` row.
4. Commits and releases row lock — serializing concurrent GPS/manual updates safely.
