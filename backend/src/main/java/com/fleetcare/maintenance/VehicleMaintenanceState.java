package com.fleetcare.maintenance;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "vehicle_maintenance_states", uniqueConstraints = {
        @UniqueConstraint(name = "uq_vms_vehicle_plan", columnNames = {"vehicle_id", "maintenance_plan_id"})
})
public class VehicleMaintenanceState {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "maintenance_plan_id", nullable = false)
    private UUID maintenancePlanId;

    @Column(name = "last_completed_date")
    private LocalDate lastCompletedDate;

    @Column(name = "last_completed_km", nullable = false, precision = 12, scale = 2)
    private BigDecimal lastCompletedKm = BigDecimal.ZERO;

    @Column(name = "next_due_date")
    private LocalDate nextDueDate;

    @Column(name = "next_due_km", precision = 12, scale = 2)
    private BigDecimal nextDueKm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private MaintenanceDueStatus status = MaintenanceDueStatus.OK;

    @Column(name = "last_evaluated_at", nullable = false)
    private Instant lastEvaluatedAt = Instant.now();

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected VehicleMaintenanceState() {
    }

    public VehicleMaintenanceState(UUID organizationId, UUID vehicleId, UUID maintenancePlanId,
                                   LocalDate lastCompletedDate, BigDecimal lastCompletedKm) {
        this.organizationId = organizationId;
        this.vehicleId = vehicleId;
        this.maintenancePlanId = maintenancePlanId;
        this.lastCompletedDate = lastCompletedDate;
        this.lastCompletedKm = lastCompletedKm == null ? BigDecimal.ZERO : lastCompletedKm;
        this.status = MaintenanceDueStatus.OK;
        this.lastEvaluatedAt = Instant.now();
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public UUID getVehicleId() { return vehicleId; }
    public UUID getMaintenancePlanId() { return maintenancePlanId; }
    public LocalDate getLastCompletedDate() { return lastCompletedDate; }
    public void setLastCompletedDate(LocalDate lastCompletedDate) { this.lastCompletedDate = lastCompletedDate; }
    public BigDecimal getLastCompletedKm() { return lastCompletedKm; }
    public void setLastCompletedKm(BigDecimal lastCompletedKm) { this.lastCompletedKm = lastCompletedKm; }
    public LocalDate getNextDueDate() { return nextDueDate; }
    public void setNextDueDate(LocalDate nextDueDate) { this.nextDueDate = nextDueDate; }
    public BigDecimal getNextDueKm() { return nextDueKm; }
    public void setNextDueKm(BigDecimal nextDueKm) { this.nextDueKm = nextDueKm; }
    public MaintenanceDueStatus getStatus() { return status; }
    public void setStatus(MaintenanceDueStatus status) { this.status = status; }
    public Instant getLastEvaluatedAt() { return lastEvaluatedAt; }
    public void setLastEvaluatedAt(Instant lastEvaluatedAt) { this.lastEvaluatedAt = lastEvaluatedAt; }
    public Long getVersion() { return version; }
}
