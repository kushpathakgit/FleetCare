package com.fleetcare.workorder;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "work_order_parts")
public class WorkOrderPart {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "work_order_id", nullable = false)
    private UUID workOrderId;

    @Column(name = "part_name", nullable = false, length = 150)
    private String partName;

    @Column(name = "part_number", length = 80)
    private String partNumber;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_cost", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitCost = BigDecimal.ZERO;

    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected WorkOrderPart() {
    }

    public WorkOrderPart(UUID organizationId, UUID workOrderId, String partName, String partNumber,
                         int quantity, BigDecimal unitCost, String notes) {
        this.organizationId = organizationId;
        this.workOrderId = workOrderId;
        this.partName = partName.trim();
        this.partNumber = partNumber;
        this.quantity = quantity;
        this.unitCost = unitCost == null ? BigDecimal.ZERO : unitCost;
        this.notes = notes;
        this.createdAt = Instant.now();
    }

    public BigDecimal lineTotal() {
        return unitCost.multiply(BigDecimal.valueOf(quantity));
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public UUID getWorkOrderId() { return workOrderId; }
    public String getPartName() { return partName; }
    public String getPartNumber() { return partNumber; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitCost() { return unitCost; }
    public String getNotes() { return notes; }
    public Instant getCreatedAt() { return createdAt; }
}
