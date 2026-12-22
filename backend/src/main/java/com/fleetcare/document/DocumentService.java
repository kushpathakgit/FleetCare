package com.fleetcare.document;

import com.fleetcare.common.audit.AuditService;
import com.fleetcare.common.exception.BadRequestException;
import com.fleetcare.common.exception.ResourceNotFoundException;
import com.fleetcare.common.security.TenantContext;
import com.fleetcare.common.util.PageResponse;
import com.fleetcare.document.dto.DocumentDtos.*;
import com.fleetcare.fleet.VehicleRepository;
import com.fleetcare.messaging.events.DomainEventTypes;
import com.fleetcare.messaging.outbox.OutboxService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class DocumentService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf", "image/png", "image/jpeg", "text/plain"
    );

    private final DocumentRepository documentRepository;
    private final VehicleRepository vehicleRepository;
    private final DocumentStorageProvider storageProvider;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final String documentsTopic;

    public DocumentService(DocumentRepository documentRepository,
                           VehicleRepository vehicleRepository,
                           DocumentStorageProvider storageProvider,
                           OutboxService outboxService,
                           AuditService auditService,
                           @Value("${fleetcare.kafka.topics.documents:fleetcare.documents}") String documentsTopic) {
        this.documentRepository = documentRepository;
        this.vehicleRepository = vehicleRepository;
        this.storageProvider = storageProvider;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.documentsTopic = documentsTopic;
    }

    @Transactional
    public DocumentResponse upload(MultipartFile file, String title, DocumentCategory category, UUID vehicleId) {
        UUID orgId = TenantContext.currentOrgId();
        UUID userId = TenantContext.currentUserId();

        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File must not be empty");
        }
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType().toLowerCase();
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new BadRequestException("Unsupported file type: " + contentType + ". Allowed: PDF, PNG, JPEG, TXT");
        }
        if (vehicleId != null && vehicleRepository.findByIdAndOrganizationId(vehicleId, orgId).isEmpty()) {
            throw new ResourceNotFoundException("Vehicle not found in your organization");
        }

        String sanitizedFilename = sanitizeFilename(file.getOriginalFilename());
        String storageKey = orgId + "/" + UUID.randomUUID() + "_" + sanitizedFilename;

        try {
            storageProvider.store(storageKey, file.getInputStream(), file.getSize(), contentType);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store uploaded file", ex);
        }

        boolean shouldIngest = category == DocumentCategory.MANUAL && "application/pdf".equals(contentType);
        IngestionStatus initialStatus = shouldIngest ? IngestionStatus.PENDING : IngestionStatus.NOT_APPLICABLE;

        Document doc = documentRepository.save(new Document(
                orgId, vehicleId, userId,
                (title == null || title.isBlank()) ? sanitizedFilename : title,
                sanitizedFilename, contentType, file.getSize(), category,
                storageProvider.providerName(), storageKey, initialStatus
        ));

        if (shouldIngest) {
            outboxService.enqueue(orgId, "DOCUMENT", doc.getId(),
                    DomainEventTypes.DOCUMENT_UPLOADED, documentsTopic,
                    Map.of(
                            "documentId", doc.getId().toString(),
                            "title", doc.getTitle(),
                            "storageKey", doc.getStorageKey(),
                            "contentType", doc.getContentType(),
                            "category", doc.getCategory().name()
                    ));
        }

        auditService.record(orgId, userId, "DOCUMENT_UPLOADED", "DOCUMENT", doc.getId(),
                Map.of("title", doc.getTitle(), "category", category.name(), "provider", storageProvider.providerName()));

        return toResponse(doc);
    }

    @Transactional
    public PresignUploadResponse createPresignedUpload(PresignUploadRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        UUID userId = TenantContext.currentUserId();

        if (!ALLOWED_CONTENT_TYPES.contains(request.contentType().toLowerCase())) {
            throw new BadRequestException("Unsupported file type: " + request.contentType());
        }
        if (request.vehicleId() != null && vehicleRepository.findByIdAndOrganizationId(request.vehicleId(), orgId).isEmpty()) {
            throw new ResourceNotFoundException("Vehicle not found in your organization");
        }

        String sanitized = sanitizeFilename(request.filename());
        String storageKey = orgId + "/" + UUID.randomUUID() + "_" + sanitized;
        String presignedUrl = storageProvider.createPresignedUploadUrl(storageKey, request.contentType())
                .orElseThrow(() -> new BadRequestException(
                        "Presigned URLs require STORAGE_PROVIDER=s3. Use POST /api/v1/documents multipart upload in local mode."
                ));

        boolean shouldIngest = request.category() == DocumentCategory.MANUAL
                && "application/pdf".equalsIgnoreCase(request.contentType());
        Document doc = documentRepository.save(new Document(
                orgId, request.vehicleId(), userId, request.title(), sanitized,
                request.contentType().toLowerCase(), request.fileSizeBytes(), request.category(),
                storageProvider.providerName(), storageKey,
                shouldIngest ? IngestionStatus.PENDING : IngestionStatus.NOT_APPLICABLE
        ));

        return new PresignUploadResponse(doc.getId(), storageProvider.providerName(), presignedUrl, storageKey);
    }

    @Transactional
    public DocumentResponse confirmUpload(UUID documentId) {
        UUID orgId = TenantContext.currentOrgId();
        Document doc = documentRepository.findByIdAndOrganizationIdAndActiveTrue(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        if (doc.getCategory() == DocumentCategory.MANUAL && "application/pdf".equalsIgnoreCase(doc.getContentType())) {
            doc.setIngestionStatus(IngestionStatus.PENDING);
            documentRepository.save(doc);
            outboxService.enqueue(orgId, "DOCUMENT", doc.getId(),
                    DomainEventTypes.DOCUMENT_UPLOADED, documentsTopic,
                    Map.of(
                            "documentId", doc.getId().toString(),
                            "title", doc.getTitle(),
                            "storageKey", doc.getStorageKey(),
                            "contentType", doc.getContentType(),
                            "category", doc.getCategory().name()
                    ));
        }
        return toResponse(doc);
    }

    @Transactional(readOnly = true)
    public PageResponse<DocumentResponse> list(DocumentCategory category, Pageable pageable) {
        UUID orgId = TenantContext.currentOrgId();
        Page<Document> page = category == null
                ? documentRepository.findByOrganizationIdAndActiveTrueOrderByCreatedAtDesc(orgId, pageable)
                : documentRepository.findByOrganizationIdAndCategoryAndActiveTrueOrderByCreatedAtDesc(orgId, category, pageable);
        return PageResponse.from(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public DocumentResponse getById(UUID documentId) {
        UUID orgId = TenantContext.currentOrgId();
        return toResponse(documentRepository.findByIdAndOrganizationIdAndActiveTrue(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found")));
    }

    @Transactional(readOnly = true)
    public byte[] downloadContent(UUID documentId) {
        UUID orgId = TenantContext.currentOrgId();
        Document doc = documentRepository.findByIdAndOrganizationIdAndActiveTrue(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        return storageProvider.read(doc.getStorageKey());
    }

    @Transactional(readOnly = true)
    public DownloadUrlResponse getDownloadUrl(UUID documentId) {
        UUID orgId = TenantContext.currentOrgId();
        Document doc = documentRepository.findByIdAndOrganizationIdAndActiveTrue(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        String url = storageProvider.createPresignedDownloadUrl(doc.getStorageKey())
                .orElse("/api/v1/documents/" + doc.getId() + "/download");
        return new DownloadUrlResponse(doc.getId(), doc.getStorageProvider(), url);
    }

    @Transactional
    public void deactivate(UUID documentId) {
        UUID orgId = TenantContext.currentOrgId();
        Document doc = documentRepository.findByIdAndOrganizationIdAndActiveTrue(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        doc.setActive(false);
        documentRepository.save(doc);
        auditService.record(orgId, TenantContext.currentUserId(), "DOCUMENT_DELETED", "DOCUMENT", doc.getId(),
                Map.of("title", doc.getTitle()));
    }

    private String sanitizeFilename(String original) {
        String name = (original == null || original.isBlank()) ? "document.pdf" : original;
        name = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        return name.length() > 150 ? name.substring(name.length() - 150) : name;
    }

    private DocumentResponse toResponse(Document d) {
        return new DocumentResponse(
                d.getId(), d.getVehicleId(), d.getTitle(), d.getOriginalFilename(),
                d.getContentType(), d.getFileSizeBytes(), d.getCategory(),
                d.getStorageProvider(), d.getIngestionStatus(), d.getIngestionError(),
                d.getPageCount(), d.getCreatedAt()
        );
    }
}
