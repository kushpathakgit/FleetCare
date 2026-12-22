package com.fleetcare.workorder;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "maintenance_records")
public class MaintenanceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "work_order_id", nullable = false, unique = true)
    private UUID workOrderId;

    @Column(name = "maintenance_plan_id")
    private UUID maintenancePlanId;

    @Column(name = "technician_id")
    private UUID technicianId;

    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;

    @Column(name = "odometer_km", nullable = false, precision = 12, scale = 2)
    private BigDecimal odometerKm;

    @Column(nullable = false)
    private String summary;

    @Column(name = "total_cost", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalCost = BigDecimal.ZERO;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected MaintenanceRecord() {
    }

    public MaintenanceRecord(UUID organizationId, UUID vehicleId, UUID workOrderId, UUID maintenancePlanId,
                             UUID technicianId, LocalDate serviceDate, BigDecimal odometerKm,
                             String summary, BigDecimal totalCost) {
        this.organizationId = organizationId;
        this.vehicleId = vehicleId;
        this.workOrderId = workOrderId;
        this.maintenancePlanId = maintenancePlanId;
        this.technicianId = technicianId;
        this.serviceDate = serviceDate;
        this.odometerKm = odometerKm;
        this.summary = summary;
        this.totalCost = totalCost == null ? BigDecimal.ZERO : totalCost;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public UUID getVehicleId() { return vehicleId; }
    public UUID getWorkOrderId() { return workOrderId; }
    public UUID getMaintenancePlanId() { return maintenancePlanId; }
    public UUID getTechnicianId() { return technicianId; }
    public LocalDate getServiceDate() { return serviceDate; }
    public BigDecimal getOdometerKm() { return odometerKm; }
    public String getSummary() { return summary; }
    public BigDecimal getTotalCost() { return totalCost; }
    public Instant getCreatedAt() { return createdAt; }
}
