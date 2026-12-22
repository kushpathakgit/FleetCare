# Database Design & Migrations

Schema management uses **Flyway** (`spring.jpa.hibernate.ddl-auto: validate`). Hibernate never auto-creates tables in production or dev.

## Migrations
1. `V1__init_schema.sql` — All 20 core multi-tenant relational tables, checks, unique constraints, and composite tenant foreign keys.
2. `V2__pgvector_document_chunks.sql` — Enables `vector` extension, creates `document_chunks(vector(1536))` with HNSW cosine index.
3. `V3__indexes_and_constraints.sql` — Performance indexes, partial unique index preventing duplicate preventive work orders, and partial outbox polling index.

## Entity Relationship Diagram

```mermaid
erDiagram
    organizations ||--o{ org_memberships : has
    users ||--o{ org_memberships : joins
    organizations ||--o{ vehicles : owns
    vehicles ||--o{ odometer_readings : logs
    organizations ||--o{ maintenance_plans : defines
    vehicles ||--o{ vehicle_maintenance_states : tracks
    maintenance_plans ||--o{ vehicle_maintenance_states : computes
    organizations ||--o{ technicians : employs
    vehicles ||--o{ work_orders : requires
    technicians ||--o{ work_order_assignments : assigned
    work_orders ||--o{ work_order_assignments : history
    work_orders ||--o{ work_order_parts : uses
    work_orders ||--|| maintenance_records : produces
    vehicles ||--o{ inspection_reports : inspected
    inspection_reports ||--o{ inspection_defects : records
    organizations ||--o{ documents : stores
    documents ||--o{ document_chunks : embeds
    organizations ||--o{ notifications : receives
    organizations ||--o{ outbox_events : emits
    processed_events }o--|| outbox_events : deduplicates
```

## Critical Database-Level Guarantees
1. **Composite Tenant Foreign Keys**: `vehicles` exposes `UNIQUE (id, organization_id)`. Tables like `work_orders`, `odometer_readings`, `inspection_reports`, `maintenance_records`, and `work_order_assignments` reference `(vehicle_id, organization_id)` — making cross-tenant FK links **impossible even via raw SQL**.
2. **Per-Tenant Uniqueness**: `UNIQUE (organization_id, vin)` and `UNIQUE (organization_id, registration_number)` allow two different organizations to register the same vehicle identifier without collision.
3. **Duplicate Preventive Work Order Prevention**:
   ```sql
   CREATE UNIQUE INDEX uq_wo_preventive_occurrence
       ON work_orders (maintenance_plan_id, vehicle_id, maintenance_occurrence_key)
       WHERE maintenance_occurrence_key IS NOT NULL AND status <> 'CANCELLED';
   ```
4. **Optimistic Locking**: `version BIGINT NOT NULL DEFAULT 0` on `vehicles`, `work_orders`, and `vehicle_maintenance_states`.
5. **Consumer Idempotency**: `UNIQUE (event_id, consumer_name)` on `processed_events`.
6. **Outbox Polling Speed**: Partial index `idx_outbox_pending_poll ON outbox_events (next_attempt_at, created_at) WHERE status = 'PENDING'`.
