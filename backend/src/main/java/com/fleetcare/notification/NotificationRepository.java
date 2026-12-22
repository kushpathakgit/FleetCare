package com.fleetcare.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    Page<Notification> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId, Pageable pageable);
    Optional<Notification> findByIdAndOrganizationId(UUID id, UUID organizationId);
    long countByOrganizationIdAndReadFlagFalse(UUID organizationId);

    @Modifying
    @Query("UPDATE Notification n SET n.readFlag = true WHERE n.organizationId = :orgId AND n.readFlag = false")
    int markAllReadForOrganization(UUID orgId);
}
