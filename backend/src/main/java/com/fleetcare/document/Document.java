package com.fleetcare.document;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "documents")
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "vehicle_id")
    private UUID vehicleId;

    @Column(name = "uploaded_by_user_id")
    private UUID uploadedByUserId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, length = 120)
    private String contentType;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private DocumentCategory category;

    @Column(name = "storage_provider", nullable = false, length = 20)
    private String storageProvider;

    @Column(name = "storage_key", nullable = false, unique = true, length = 500)
    private String storageKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "ingestion_status", nullable = false, length = 32)
    private IngestionStatus ingestionStatus = IngestionStatus.NOT_APPLICABLE;

    @Column(name = "ingestion_error")
    private String ingestionError;

    @Column(name = "page_count")
    private Integer pageCount;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected Document() {
    }

    public Document(UUID organizationId, UUID vehicleId, UUID uploadedByUserId, String title,
                    String originalFilename, String contentType, long fileSizeBytes,
                    DocumentCategory category, String storageProvider, String storageKey,
                    IngestionStatus ingestionStatus) {
        this.organizationId = organizationId;
        this.vehicleId = vehicleId;
        this.uploadedByUserId = uploadedByUserId;
        this.title = title.trim();
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.fileSizeBytes = fileSizeBytes;
        this.category = category;
        this.storageProvider = storageProvider;
        this.storageKey = storageKey;
        this.ingestionStatus = ingestionStatus;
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
    public UUID getVehicleId() { return vehicleId; }
    public UUID getUploadedByUserId() { return uploadedByUserId; }
    public String getTitle() { return title; }
    public String getOriginalFilename() { return originalFilename; }
    public String getContentType() { return contentType; }
    public long getFileSizeBytes() { return fileSizeBytes; }
    public DocumentCategory getCategory() { return category; }
    public String getStorageProvider() { return storageProvider; }
    public String getStorageKey() { return storageKey; }
    public IngestionStatus getIngestionStatus() { return ingestionStatus; }
    public void setIngestionStatus(IngestionStatus ingestionStatus) { this.ingestionStatus = ingestionStatus; }
    public String getIngestionError() { return ingestionError; }
    public void setIngestionError(String ingestionError) { this.ingestionError = ingestionError; }
    public Integer getPageCount() { return pageCount; }
    public void setPageCount(Integer pageCount) { this.pageCount = pageCount; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
}
