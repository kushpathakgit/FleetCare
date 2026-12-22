package com.fleetcare.document;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {
    Page<Document> findByOrganizationIdAndActiveTrueOrderByCreatedAtDesc(UUID organizationId, Pageable pageable);
    Page<Document> findByOrganizationIdAndCategoryAndActiveTrueOrderByCreatedAtDesc(
            UUID organizationId, DocumentCategory category, Pageable pageable
    );
    Optional<Document> findByIdAndOrganizationIdAndActiveTrue(UUID id, UUID organizationId);
    Optional<Document> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
