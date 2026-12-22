package com.fleetcare.fleet;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "odometer_readings")
public class OdometerReading {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "reading_km", nullable = false, precision = 12, scale = 2)
    private BigDecimal readingKm;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "recorded_by_user_id")
    private UUID recordedByUserId;

    @Column(nullable = false, length = 40)
    private String source = "MANUAL";

    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected OdometerReading() {
    }

    public OdometerReading(UUID organizationId, UUID vehicleId, BigDecimal readingKm,
                           Instant recordedAt, UUID recordedByUserId, String source, String notes) {
        this.organizationId = organizationId;
        this.vehicleId = vehicleId;
        this.readingKm = readingKm;
        this.recordedAt = recordedAt == null ? Instant.now() : recordedAt;
        this.recordedByUserId = recordedByUserId;
        this.source = (source == null || source.isBlank()) ? "MANUAL" : source.trim().toUpperCase();
        this.notes = notes;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public UUID getVehicleId() { return vehicleId; }
    public BigDecimal getReadingKm() { return readingKm; }
    public Instant getRecordedAt() { return recordedAt; }
    public UUID getRecordedByUserId() { return recordedByUserId; }
    public String getSource() { return source; }
    public String getNotes() { return notes; }
    public Instant getCreatedAt() { return createdAt; }
}
