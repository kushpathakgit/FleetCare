package com.fleetcare.workorder;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "work_orders", uniqueConstraints = {
        @UniqueConstraint(name = "uq_wo_org_number", columnNames = {"organization_id", "work_order_number"})
})
public class WorkOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "work_order_number", nullable = false, length = 40)
    private String workOrderNumber;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "maintenance_plan_id")
    private UUID maintenancePlanId;

    @Column(name = "assigned_technician_id")
    private UUID assignedTechnicianId;

    @Column(name = "created_by_user_id")
    private UUID createdByUserId;

    @Column(nullable = false, length = 200)
    private String title;

    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private WorkOrderStatus status = WorkOrderStatus.CREATED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WorkOrderPriority priority = WorkOrderPriority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 32)
    private WorkOrderSourceType sourceType = WorkOrderSourceType.MANUAL;

    @Column(name = "maintenance_occurrence_key", length = 120)
    private String maintenanceOccurrenceKey;

    @Column(name = "repair_notes")
    private String repairNotes;

    @Column(name = "estimated_cost", precision = 12, scale = 2)
    private BigDecimal estimatedCost;

    @Column(name = "actual_cost", precision = 12, scale = 2)
    private BigDecimal actualCost;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "odometer_at_completion_km", precision = 12, scale = 2)
    private BigDecimal odometerAtCompletionKm;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected WorkOrder() {
    }

    public WorkOrder(UUID organizationId, String workOrderNumber, UUID vehicleId, UUID maintenancePlanId,
                     UUID createdByUserId, String title, String description, WorkOrderPriority priority,
                     WorkOrderSourceType sourceType, String maintenanceOccurrenceKey,
                     BigDecimal estimatedCost, LocalDate dueDate) {
        this.organizationId = organizationId;
        this.workOrderNumber = workOrderNumber;
        this.vehicleId = vehicleId;
        this.maintenancePlanId = maintenancePlanId;
        this.createdByUserId = createdByUserId;
        this.title = title.trim();
        this.description = description;
        this.status = WorkOrderStatus.CREATED;
        this.priority = priority == null ? WorkOrderPriority.MEDIUM : priority;
        this.sourceType = sourceType == null ? WorkOrderSourceType.MANUAL : sourceType;
        this.maintenanceOccurrenceKey = maintenanceOccurrenceKey;
        this.estimatedCost = estimatedCost;
        this.dueDate = dueDate;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public String getWorkOrderNumber() { return workOrderNumber; }
    public UUID getVehicleId() { return vehicleId; }
    public UUID getMaintenancePlanId() { return maintenancePlanId; }
    public UUID getAssignedTechnicianId() { return assignedTechnicianId; }
    public void setAssignedTechnicianId(UUID assignedTechnicianId) { this.assignedTechnicianId = assignedTechnicianId; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title.trim(); }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public WorkOrderStatus getStatus() { return status; }
    public void setStatus(WorkOrderStatus status) { this.status = status; }
    public WorkOrderPriority getPriority() { return priority; }
    public void setPriority(WorkOrderPriority priority) { this.priority = priority; }
    public WorkOrderSourceType getSourceType() { return sourceType; }
    public String getMaintenanceOccurrenceKey() { return maintenanceOccurrenceKey; }
    public String getRepairNotes() { return repairNotes; }
    public void setRepairNotes(String repairNotes) { this.repairNotes = repairNotes; }
    public BigDecimal getEstimatedCost() { return estimatedCost; }
    public void setEstimatedCost(BigDecimal estimatedCost) { this.estimatedCost = estimatedCost; }
    public BigDecimal getActualCost() { return actualCost; }
    public void setActualCost(BigDecimal actualCost) { this.actualCost = actualCost; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public BigDecimal getOdometerAtCompletionKm() { return odometerAtCompletionKm; }
    public void setOdometerAtCompletionKm(BigDecimal odometerAtCompletionKm) { this.odometerAtCompletionKm = odometerAtCompletionKm; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
