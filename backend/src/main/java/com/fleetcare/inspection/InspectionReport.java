package com.fleetcare.inspection;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "inspection_reports")
public class InspectionReport {

    public enum Condition { GOOD, NEEDS_ATTENTION, CRITICAL }
    public enum Status { DRAFT, SUBMITTED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "inspector_user_id")
    private UUID inspectorUserId;

    @Column(name = "attachment_document_id")
    private UUID attachmentDocumentId;

    @Column(name = "follow_up_work_order_id")
    private UUID followUpWorkOrderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "overall_condition", nullable = false, length = 32)
    private Condition overallCondition;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.DRAFT;

    @Column(nullable = false)
    private String observations;

    @Column(name = "odometer_km", precision = 12, scale = 2)
    private BigDecimal odometerKm;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "ai_summary_json", columnDefinition = "jsonb")
    private String aiSummaryJson;

    @Column(name = "ai_reviewed_by_user_id")
    private UUID aiReviewedByUserId;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @OneToMany(mappedBy = "inspection", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<InspectionDefect> defects = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected InspectionReport() {
    }

    public InspectionReport(UUID organizationId, UUID vehicleId, UUID inspectorUserId,
                            Condition overallCondition, String observations,
                            BigDecimal odometerKm, UUID attachmentDocumentId) {
        this.organizationId = organizationId;
        this.vehicleId = vehicleId;
        this.inspectorUserId = inspectorUserId;
        this.overallCondition = overallCondition;
        this.observations = observations;
        this.odometerKm = odometerKm;
        this.attachmentDocumentId = attachmentDocumentId;
        this.status = Status.DRAFT;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public void addDefect(InspectionDefect defect) {
        defect.setInspection(this);
        this.defects.add(defect);
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public UUID getVehicleId() { return vehicleId; }
    public UUID getInspectorUserId() { return inspectorUserId; }
    public UUID getAttachmentDocumentId() { return attachmentDocumentId; }
    public UUID getFollowUpWorkOrderId() { return followUpWorkOrderId; }
    public void setFollowUpWorkOrderId(UUID followUpWorkOrderId) { this.followUpWorkOrderId = followUpWorkOrderId; }
    public Condition getOverallCondition() { return overallCondition; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getObservations() { return observations; }
    public BigDecimal getOdometerKm() { return odometerKm; }
    public String getAiSummaryJson() { return aiSummaryJson; }
    public void setAiSummaryJson(String aiSummaryJson) { this.aiSummaryJson = aiSummaryJson; }
    public UUID getAiReviewedByUserId() { return aiReviewedByUserId; }
    public void setAiReviewedByUserId(UUID aiReviewedByUserId) { this.aiReviewedByUserId = aiReviewedByUserId; }
    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }
    public List<InspectionDefect> getDefects() { return defects; }
    public Instant getCreatedAt() { return createdAt; }
}
