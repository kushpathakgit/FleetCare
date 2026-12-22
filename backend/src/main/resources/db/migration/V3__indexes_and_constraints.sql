-- ==============================================================================
-- FleetCare Database Schema - V3: Performance Indexes & Duplicate Prevention
-- ==============================================================================

-- Prevent duplicate active work orders for the same preventive maintenance occurrence
CREATE UNIQUE INDEX uq_wo_preventive_occurrence
    ON work_orders (maintenance_plan_id, vehicle_id, maintenance_occurrence_key)
    WHERE maintenance_occurrence_key IS NOT NULL AND status <> 'CANCELLED';

-- Tenant-scoped query indexes
CREATE INDEX idx_memberships_user ON org_memberships (user_id);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id) WHERE revoked = FALSE;

CREATE INDEX idx_vehicles_org_status ON vehicles (organization_id, status);
CREATE INDEX idx_vehicles_org_category ON vehicles (organization_id, category);
CREATE INDEX idx_odometer_vehicle_recorded ON odometer_readings (vehicle_id, recorded_at DESC);

CREATE INDEX idx_plans_org_active ON maintenance_plans (organization_id, active);
CREATE INDEX idx_vms_org_status ON vehicle_maintenance_states (organization_id, status);

CREATE INDEX idx_wo_org_status ON work_orders (organization_id, status);
CREATE INDEX idx_wo_org_vehicle ON work_orders (organization_id, vehicle_id);
CREATE INDEX idx_wo_org_tech ON work_orders (organization_id, assigned_technician_id);
CREATE INDEX idx_wo_org_created ON work_orders (organization_id, created_at DESC);

CREATE INDEX idx_mr_org_vehicle_date ON maintenance_records (organization_id, vehicle_id, service_date DESC);
CREATE INDEX idx_insp_org_vehicle ON inspection_reports (organization_id, vehicle_id, created_at DESC);
CREATE INDEX idx_docs_org_active ON documents (organization_id, active, category);
CREATE INDEX idx_notifications_org_read ON notifications (organization_id, read_flag, created_at DESC);

-- Outbox polling index (for SELECT ... FOR UPDATE SKIP LOCKED)
CREATE INDEX idx_outbox_pending_poll
    ON outbox_events (next_attempt_at, created_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_audit_org_created ON audit_logs (organization_id, created_at DESC);
