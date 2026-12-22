# Work Order Lifecycle State Machine

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> TRIAGED
    CREATED --> CANCELLED
    TRIAGED --> ASSIGNED
    TRIAGED --> CANCELLED
    ASSIGNED --> IN_PROGRESS
    ASSIGNED --> CANCELLED
    IN_PROGRESS --> WAITING_FOR_PARTS
    WAITING_FOR_PARTS --> IN_PROGRESS
    IN_PROGRESS --> COMPLETED
    COMPLETED --> [*]
    CANCELLED --> [*]
```

Enforced by `com.fleetcare.workorder.WorkOrderStateMachine`. Any disallowed transition returns **HTTP `409 Conflict`**.
- Assigning a technician (`POST /api/v1/work-orders/{id}/assign`) requires status `TRIAGED` (moves to `ASSIGNED`) or allows reassignment while `ASSIGNED`, `IN_PROGRESS`, or `WAITING_FOR_PARTS`.
- Moving to `IN_PROGRESS` sets `startedAt` and transitions an `ACTIVE` vehicle to `IN_MAINTENANCE`.
- Completing a work order requires calling `POST /api/v1/work-orders/{id}/complete` (direct transition via `/transition` is rejected with `400 Bad Request`).
