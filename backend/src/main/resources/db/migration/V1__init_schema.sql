-- ==============================================================================
-- FleetCare Database Schema - V1: Core Multi-Tenant Relational Tables
-- ==============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ------------------------------------------------------------------------------
-- 1. Organizations & Identity
-- ------------------------------------------------------------------------------
CREATE TABLE organizations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(150) NOT NULL,
    slug            VARCHAR(100) NOT NULL UNIQUE,
    industry        VARCHAR(100),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email           VARCHAR(255) NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    phone           VARCHAR(30),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE org_memberships (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role            VARCHAR(32) NOT NULL CHECK (role IN ('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER', 'TECHNICIAN')),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_org_membership_org_user UNIQUE (organization_id, user_id)
);

CREATE TABLE refresh_tokens (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    token_hash      VARCHAR(128) NOT NULL UNIQUE,
    expires_at      TIMESTAMPTZ NOT NULL,
    revoked         BOOLEAN NOT NULL DEFAULT FALSE,
    revoked_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ------------------------------------------------------------------------------
-- 2. Fleet Management
-- ------------------------------------------------------------------------------
CREATE TABLE vehicles (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    vin                 VARCHAR(32) NOT NULL,
    registration_number VARCHAR(32) NOT NULL,
    make                VARCHAR(80) NOT NULL,
    model               VARCHAR(80) NOT NULL,
    category            VARCHAR(60) NOT NULL DEFAULT 'GENERAL',
    manufacturing_year  INT NOT NULL CHECK (manufacturing_year BETWEEN 1980 AND 2100),
    fuel_type           VARCHAR(32) NOT NULL CHECK (fuel_type IN ('PETROL', 'DIESEL', 'ELECTRIC', 'HYBRID', 'CNG')),
    current_odometer_km NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (current_odometer_km >= 0),
    status              VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'IN_MAINTENANCE', 'OUT_OF_SERVICE', 'DECOMMISSIONED')),
    last_service_date   DATE,
    last_service_km     NUMERIC(12, 2),
    version             BIGINT NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_vehicles_org_vin UNIQUE (organization_id, vin),
    CONSTRAINT uq_vehicles_org_reg UNIQUE (organization_id, registration_number),
    CONSTRAINT uq_vehicles_id_org UNIQUE (id, organization_id)
);

CREATE TABLE odometer_readings (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL,
    vehicle_id          UUID NOT NULL,
    reading_km          NUMERIC(12, 2) NOT NULL CHECK (reading_km >= 0),
    recorded_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    recorded_by_user_id UUID REFERENCES users(id),
    source              VARCHAR(40) NOT NULL DEFAULT 'MANUAL',
    notes               TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_odometer_vehicle_org FOREIGN KEY (vehicle_id, organization_id)
        REFERENCES vehicles(id, organization_id) ON DELETE CASCADE
);

-- ------------------------------------------------------------------------------
-- 3. Preventive Maintenance Scheduling
-- ------------------------------------------------------------------------------
CREATE TABLE maintenance_plans (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name                VARCHAR(150) NOT NULL,
    description         TEXT,
    category            VARCHAR(60) NOT NULL DEFAULT 'GENERAL',
    vehicle_id          UUID,
    interval_km         NUMERIC(12, 2) CHECK (interval_km IS NULL OR interval_km > 0),
    interval_months     INT CHECK (interval_months IS NULL OR interval_months > 0),
    priority            VARCHAR(20) NOT NULL DEFAULT 'MEDIUM' CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_plan_interval_present CHECK (interval_km IS NOT NULL OR interval_months IS NOT NULL),
    CONSTRAINT fk_plan_vehicle_org FOREIGN KEY (vehicle_id, organization_id)
        REFERENCES vehicles(id, organization_id) ON DELETE CASCADE,
    CONSTRAINT uq_plan_id_org UNIQUE (id, organization_id)
);

CREATE TABLE vehicle_maintenance_states (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL,
    vehicle_id          UUID NOT NULL,
    maintenance_plan_id UUID NOT NULL,
    last_completed_date DATE,
    last_completed_km   NUMERIC(12, 2) NOT NULL DEFAULT 0,
    next_due_date       DATE,
    next_due_km         NUMERIC(12, 2),
    status              VARCHAR(32) NOT NULL DEFAULT 'OK' CHECK (status IN ('OK', 'UPCOMING', 'DUE', 'OVERDUE')),
    last_evaluated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version             BIGINT NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_vms_vehicle_plan UNIQUE (vehicle_id, maintenance_plan_id),
    CONSTRAINT fk_vms_vehicle_org FOREIGN KEY (vehicle_id, organization_id)
        REFERENCES vehicles(id, organization_id) ON DELETE CASCADE,
    CONSTRAINT fk_vms_plan_org FOREIGN KEY (maintenance_plan_id, organization_id)
        REFERENCES maintenance_plans(id, organization_id) ON DELETE CASCADE
);

-- ------------------------------------------------------------------------------
-- 4. Technicians
-- ------------------------------------------------------------------------------
CREATE TABLE technicians (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    user_id             UUID REFERENCES users(id) ON DELETE SET NULL,
    employee_code       VARCHAR(40) NOT NULL,
    full_name           VARCHAR(150) NOT NULL,
    email               VARCHAR(255) NOT NULL,
    phone               VARCHAR(30),
    specialization      VARCHAR(100) NOT NULL DEFAULT 'GENERAL',
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_tech_org_code UNIQUE (organization_id, employee_code),
    CONSTRAINT uq_tech_id_org UNIQUE (id, organization_id)
);

-- ------------------------------------------------------------------------------
-- 5. Work Orders & Parts
-- ------------------------------------------------------------------------------
CREATE TABLE work_orders (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id             UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    work_order_number           VARCHAR(40) NOT NULL,
    vehicle_id                  UUID NOT NULL,
    maintenance_plan_id         UUID,
    assigned_technician_id      UUID,
    created_by_user_id          UUID REFERENCES users(id),
    title                       VARCHAR(200) NOT NULL,
    description                 TEXT,
    status                      VARCHAR(32) NOT NULL DEFAULT 'CREATED' CHECK (
        status IN ('CREATED', 'TRIAGED', 'ASSIGNED', 'IN_PROGRESS', 'WAITING_FOR_PARTS', 'COMPLETED', 'CANCELLED')
    ),
    priority                    VARCHAR(20) NOT NULL DEFAULT 'MEDIUM' CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    source_type                 VARCHAR(32) NOT NULL DEFAULT 'MANUAL' CHECK (source_type IN ('MANUAL', 'PREVENTIVE', 'INSPECTION')),
    maintenance_occurrence_key  VARCHAR(120),
    repair_notes                TEXT,
    estimated_cost              NUMERIC(12, 2) CHECK (estimated_cost IS NULL OR estimated_cost >= 0),
    actual_cost                 NUMERIC(12, 2) CHECK (actual_cost IS NULL OR actual_cost >= 0),
    due_date                    DATE,
    started_at                  TIMESTAMPTZ,
    completed_at                TIMESTAMPTZ,
    odometer_at_completion_km   NUMERIC(12, 2),
    version                     BIGINT NOT NULL DEFAULT 0,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_wo_org_number UNIQUE (organization_id, work_order_number),
    CONSTRAINT uq_wo_id_org UNIQUE (id, organization_id),
    CONSTRAINT fk_wo_vehicle_org FOREIGN KEY (vehicle_id, organization_id)
        REFERENCES vehicles(id, organization_id) ON DELETE RESTRICT,
    CONSTRAINT fk_wo_plan_org FOREIGN KEY (maintenance_plan_id, organization_id)
        REFERENCES maintenance_plans(id, organization_id) ON DELETE SET NULL,
    CONSTRAINT fk_wo_tech_org FOREIGN KEY (assigned_technician_id, organization_id)
        REFERENCES technicians(id, organization_id) ON DELETE SET NULL
);

CREATE TABLE work_order_parts (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL,
    work_order_id       UUID NOT NULL,
    part_name           VARCHAR(150) NOT NULL,
    part_number         VARCHAR(80),
    quantity            INT NOT NULL CHECK (quantity > 0),
    unit_cost           NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (unit_cost >= 0),
    notes               TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_wop_wo_org FOREIGN KEY (work_order_id, organization_id)
        REFERENCES work_orders(id, organization_id) ON DELETE CASCADE
);

CREATE TABLE work_order_assignments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL,
    work_order_id       UUID NOT NULL,
    technician_id       UUID NOT NULL,
    assigned_by_user_id UUID REFERENCES users(id),
    assigned_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    unassigned_at       TIMESTAMPTZ,
    notes               TEXT,
    CONSTRAINT fk_woa_wo_org FOREIGN KEY (work_order_id, organization_id)
        REFERENCES work_orders(id, organization_id) ON DELETE CASCADE,
    CONSTRAINT fk_woa_tech_org FOREIGN KEY (technician_id, organization_id)
        REFERENCES technicians(id, organization_id) ON DELETE CASCADE
);

-- ------------------------------------------------------------------------------
-- 6. Maintenance Records (Immutable History Created on Work Order Completion)
-- ------------------------------------------------------------------------------
CREATE TABLE maintenance_records (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL,
    vehicle_id          UUID NOT NULL,
    work_order_id       UUID NOT NULL UNIQUE,
    maintenance_plan_id UUID,
    technician_id       UUID,
    service_date        DATE NOT NULL,
    odometer_km         NUMERIC(12, 2) NOT NULL,
    summary             TEXT NOT NULL,
    total_cost          NUMERIC(12, 2) NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_mr_vehicle_org FOREIGN KEY (vehicle_id, organization_id)
        REFERENCES vehicles(id, organization_id) ON DELETE RESTRICT,
    CONSTRAINT fk_mr_wo_org FOREIGN KEY (work_order_id, organization_id)
        REFERENCES work_orders(id, organization_id) ON DELETE RESTRICT
);

-- ------------------------------------------------------------------------------
-- 7. Documents (Metadata Only — Files Stored in S3 or Local Dev Storage)
-- ------------------------------------------------------------------------------
CREATE TABLE documents (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    vehicle_id          UUID,
    uploaded_by_user_id UUID REFERENCES users(id),
    title               VARCHAR(200) NOT NULL,
    original_filename   VARCHAR(255) NOT NULL,
    content_type        VARCHAR(120) NOT NULL,
    file_size_bytes     BIGINT NOT NULL CHECK (file_size_bytes >= 0),
    category            VARCHAR(40) NOT NULL CHECK (category IN ('MANUAL', 'INSPECTION_REPORT', 'INVOICE', 'REGISTRATION', 'OTHER')),
    storage_provider    VARCHAR(20) NOT NULL CHECK (storage_provider IN ('LOCAL', 'S3')),
    storage_key         VARCHAR(500) NOT NULL UNIQUE,
    ingestion_status    VARCHAR(32) NOT NULL DEFAULT 'PENDING' CHECK (ingestion_status IN ('NOT_APPLICABLE', 'PENDING', 'PROCESSING', 'INGESTED', 'FAILED')),
    ingestion_error     TEXT,
    page_count          INT,
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_doc_vehicle_org FOREIGN KEY (vehicle_id, organization_id)
        REFERENCES vehicles(id, organization_id) ON DELETE SET NULL,
    CONSTRAINT uq_doc_id_org UNIQUE (id, organization_id)
);

-- ------------------------------------------------------------------------------
-- 8. Inspections
-- ------------------------------------------------------------------------------
CREATE TABLE inspection_reports (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id         UUID NOT NULL,
    vehicle_id              UUID NOT NULL,
    inspector_user_id       UUID REFERENCES users(id),
    attachment_document_id  UUID,
    follow_up_work_order_id UUID,
    overall_condition       VARCHAR(32) NOT NULL CHECK (overall_condition IN ('GOOD', 'NEEDS_ATTENTION', 'CRITICAL')),
    status                  VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'SUBMITTED')),
    observations            TEXT NOT NULL,
    odometer_km             NUMERIC(12, 2),
    ai_summary_json         JSONB,
    ai_reviewed_by_user_id  UUID REFERENCES users(id),
    submitted_at            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_insp_vehicle_org FOREIGN KEY (vehicle_id, organization_id)
        REFERENCES vehicles(id, organization_id) ON DELETE RESTRICT,
    CONSTRAINT fk_insp_doc_org FOREIGN KEY (attachment_document_id, organization_id)
        REFERENCES documents(id, organization_id) ON DELETE SET NULL,
    CONSTRAINT fk_insp_wo_org FOREIGN KEY (follow_up_work_order_id, organization_id)
        REFERENCES work_orders(id, organization_id) ON DELETE SET NULL
);

CREATE TABLE inspection_defects (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    inspection_id   UUID NOT NULL REFERENCES inspection_reports(id) ON DELETE CASCADE,
    component       VARCHAR(100) NOT NULL,
    severity        VARCHAR(20) NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    description     TEXT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ------------------------------------------------------------------------------
-- 9. Notifications
-- ------------------------------------------------------------------------------
CREATE TABLE notifications (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    recipient_user_id UUID REFERENCES users(id) ON DELETE CASCADE,
    type            VARCHAR(50) NOT NULL,
    title           VARCHAR(200) NOT NULL,
    message         TEXT NOT NULL,
    reference_type  VARCHAR(40),
    reference_id    UUID,
    read_flag       BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ------------------------------------------------------------------------------
-- 10. Transactional Outbox & Consumer Idempotency
-- ------------------------------------------------------------------------------
CREATE TABLE outbox_events (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL,
    aggregate_type  VARCHAR(60) NOT NULL,
    aggregate_id    UUID NOT NULL,
    event_type      VARCHAR(60) NOT NULL,
    topic           VARCHAR(120) NOT NULL,
    message_key     VARCHAR(120) NOT NULL,
    payload         JSONB NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED')),
    retry_count     INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at    TIMESTAMPTZ,
    last_error      TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE processed_events (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id        UUID NOT NULL,
    consumer_name   VARCHAR(100) NOT NULL,
    event_type      VARCHAR(60) NOT NULL,
    processed_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_processed_event_consumer UNIQUE (event_id, consumer_name)
);

-- ------------------------------------------------------------------------------
-- 11. Audit Logs
-- ------------------------------------------------------------------------------
CREATE TABLE audit_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID,
    actor_user_id   UUID,
    action          VARCHAR(80) NOT NULL,
    entity_type     VARCHAR(60) NOT NULL,
    entity_id       UUID,
    details         JSONB,
    ip_address      VARCHAR(64),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
