package com.fleetcare.fleet;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "vehicles", uniqueConstraints = {
        @UniqueConstraint(name = "uq_vehicles_org_vin", columnNames = {"organization_id", "vin"}),
        @UniqueConstraint(name = "uq_vehicles_org_reg", columnNames = {"organization_id", "registration_number"})
})
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(nullable = false, length = 32)
    private String vin;

    @Column(name = "registration_number", nullable = false, length = 32)
    private String registrationNumber;

    @Column(nullable = false, length = 80)
    private String make;

    @Column(nullable = false, length = 80)
    private String model;

    @Column(nullable = false, length = 60)
    private String category = "GENERAL";

    @Column(name = "manufacturing_year", nullable = false)
    private int manufacturingYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "fuel_type", nullable = false, length = 32)
    private FuelType fuelType;

    @Column(name = "current_odometer_km", nullable = false, precision = 12, scale = 2)
    private BigDecimal currentOdometerKm = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private VehicleStatus status = VehicleStatus.ACTIVE;

    @Column(name = "last_service_date")
    private LocalDate lastServiceDate;

    @Column(name = "last_service_km", precision = 12, scale = 2)
    private BigDecimal lastServiceKm;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected Vehicle() {
    }

    public Vehicle(UUID organizationId, String vin, String registrationNumber, String make, String model,
                   String category, int manufacturingYear, FuelType fuelType, BigDecimal currentOdometerKm) {
        this.organizationId = organizationId;
        this.vin = vin.trim().toUpperCase();
        this.registrationNumber = registrationNumber.trim().toUpperCase();
        this.make = make.trim();
        this.model = model.trim();
        this.category = (category == null || category.isBlank()) ? "GENERAL" : category.trim().toUpperCase();
        this.manufacturingYear = manufacturingYear;
        this.fuelType = fuelType;
        this.currentOdometerKm = currentOdometerKm == null ? BigDecimal.ZERO : currentOdometerKm;
        this.status = VehicleStatus.ACTIVE;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public String getVin() { return vin; }
    public String getRegistrationNumber() { return registrationNumber; }
    public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber.trim().toUpperCase(); }
    public String getMake() { return make; }
    public void setMake(String make) { this.make = make.trim(); }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model.trim(); }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = (category == null || category.isBlank()) ? "GENERAL" : category.trim().toUpperCase(); }
    public int getManufacturingYear() { return manufacturingYear; }
    public void setManufacturingYear(int manufacturingYear) { this.manufacturingYear = manufacturingYear; }
    public FuelType getFuelType() { return fuelType; }
    public void setFuelType(FuelType fuelType) { this.fuelType = fuelType; }
    public BigDecimal getCurrentOdometerKm() { return currentOdometerKm; }
    public void setCurrentOdometerKm(BigDecimal currentOdometerKm) { this.currentOdometerKm = currentOdometerKm; }
    public VehicleStatus getStatus() { return status; }
    public void setStatus(VehicleStatus status) { this.status = status; }
    public LocalDate getLastServiceDate() { return lastServiceDate; }
    public void setLastServiceDate(LocalDate lastServiceDate) { this.lastServiceDate = lastServiceDate; }
    public BigDecimal getLastServiceKm() { return lastServiceKm; }
    public void setLastServiceKm(BigDecimal lastServiceKm) { this.lastServiceKm = lastServiceKm; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
