package com.fleetcare.inspection;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inspection_defects")
public class InspectionDefect {

    public enum Severity { LOW, MEDIUM, HIGH, CRITICAL }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inspection_id", nullable = false)
    private InspectionReport inspection;

    @Column(nullable = false, length = 100)
    private String component;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Severity severity;

    @Column(nullable = false)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected InspectionDefect() {
    }

    public InspectionDefect(String component, Severity severity, String description) {
        this.component = component.trim();
        this.severity = severity;
        this.description = description.trim();
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    void setInspection(InspectionReport inspection) { this.inspection = inspection; }
    public String getComponent() { return component; }
    public Severity getSeverity() { return severity; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
}
