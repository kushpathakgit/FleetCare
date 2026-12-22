# Scenario-Based System Design Questions (6 Q&A)

**Q1. Two technicians edit the same work order simultaneously. What happens?**
The first save increments `work_orders.version` from `0` to `1`. The second request submits `version: 0`; `WorkOrderService.checkVersion()` (and JPA `@Version`) detects the mismatch and `GlobalExceptionHandler` returns HTTP `409 Conflict` asking the user to refresh.

**Q2. Two GPS devices send odometer updates (`12500` and `13000`) for the same vehicle at the exact same millisecond. What happens?**
`VehicleService.recordOdometer()` acquires a PostgreSQL `FOR UPDATE` row lock (`PESSIMISTIC_WRITE`). Whichever runs first updates `currentOdometerKm` to its value; the second then reads the committed value. If the second is lower (`12500 < 13000`), it is rejected with HTTP `400`. The final value is guaranteed monotonic (`13000`).

**Q3. An attacker steals a valid JWT for Org A and sends `POST /api/v1/vehicles` with `"organizationId": "<orgB>"` in the JSON body. What happens?**
`CreateVehicleRequest` does not even accept an `organizationId` field, and `VehicleService` derives the tenant strictly from `TenantContext.currentOrgId()` (validated from JWT + DB membership). Org B is completely untouched.

**Q4. A user uploads a 20 MB brake manual PDF. Why doesn't PostgreSQL slow down?**
Binary bytes go to object storage (`LocalDocumentStorageProvider` in dev, `S3DocumentStorageProvider` with presigned URLs in prod). PostgreSQL only stores lightweight metadata (`documents`) and extracted chunk text + vectors (`document_chunks`).

**Q5. The monthly maintenance cron job triggers on two horizontally scaled app instances at midnight. Will duplicate work orders be created?**
No — the partial unique index `uq_wo_preventive_occurrence` rejects duplicate active work orders for the same `(maintenance_plan_id, vehicle_id, maintenance_occurrence_key)` atomically at the database level.

**Q6. What happens if OpenAI is down during a vehicle safety inspection?**
The technician clicks "AI Summarize", receives HTTP `503` ("AI provider is currently unavailable. Please complete the inspection manually"), and proceeds directly to saving and submitting the inspection report and creating a follow-up work order.
