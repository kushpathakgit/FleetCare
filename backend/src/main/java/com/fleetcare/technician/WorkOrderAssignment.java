package com.fleetcare.technician;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "work_order_assignments")
public class WorkOrderAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "work_order_id", nullable = false)
    private UUID workOrderId;

    @Column(name = "technician_id", nullable = false)
    private UUID technicianId;

    @Column(name = "assigned_by_user_id")
    private UUID assignedByUserId;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt = Instant.now();

    @Column(name = "unassigned_at")
    private Instant unassignedAt;

    private String notes;

    protected WorkOrderAssignment() {
    }

    public WorkOrderAssignment(UUID organizationId, UUID workOrderId, UUID technicianId,
                               UUID assignedByUserId, String notes) {
        this.organizationId = organizationId;
        this.workOrderId = workOrderId;
        this.technicianId = technicianId;
        this.assignedByUserId = assignedByUserId;
        this.assignedAt = Instant.now();
        this.notes = notes;
    }

    public void unassign() {
        this.unassignedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public UUID getWorkOrderId() { return workOrderId; }
    public UUID getTechnicianId() { return technicianId; }
    public UUID getAssignedByUserId() { return assignedByUserId; }
    public Instant getAssignedAt() { return assignedAt; }
    public Instant getUnassignedAt() { return unassignedAt; }
    public String getNotes() { return notes; }
}
