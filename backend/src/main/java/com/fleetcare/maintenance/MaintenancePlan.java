package com.fleetcare.maintenance;

import com.fleetcare.workorder.WorkOrderPriority;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "maintenance_plans")
public class MaintenancePlan {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(nullable = false, length = 150)
    private String name;

    private String description;

    @Column(nullable = false, length = 60)
    private String category = "GENERAL";

    @Column(name = "vehicle_id")
    private UUID vehicleId;

    @Column(name = "interval_km", precision = 12, scale = 2)
    private BigDecimal intervalKm;

    @Column(name = "interval_months")
    private Integer intervalMonths;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WorkOrderPriority priority = WorkOrderPriority.MEDIUM;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected MaintenancePlan() {
    }

    public MaintenancePlan(UUID organizationId, String name, String description, String category,
                           UUID vehicleId, BigDecimal intervalKm, Integer intervalMonths,
                           WorkOrderPriority priority) {
        this.organizationId = organizationId;
        this.name = name.trim();
        this.description = description;
        this.category = (category == null || category.isBlank()) ? "GENERAL" : category.trim().toUpperCase();
        this.vehicleId = vehicleId;
        this.intervalKm = intervalKm;
        this.intervalMonths = intervalMonths;
        this.priority = priority == null ? WorkOrderPriority.MEDIUM : priority;
        this.active = true;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name.trim(); }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category.trim().toUpperCase(); }
    public UUID getVehicleId() { return vehicleId; }
    public void setVehicleId(UUID vehicleId) { this.vehicleId = vehicleId; }
    public BigDecimal getIntervalKm() { return intervalKm; }
    public void setIntervalKm(BigDecimal intervalKm) { this.intervalKm = intervalKm; }
    public Integer getIntervalMonths() { return intervalMonths; }
    public void setIntervalMonths(Integer intervalMonths) { this.intervalMonths = intervalMonths; }
    public WorkOrderPriority getPriority() { return priority; }
    public void setPriority(WorkOrderPriority priority) { this.priority = priority; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
}
