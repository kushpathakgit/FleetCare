package com.fleetcare.organization;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrgMembershipRepository extends JpaRepository<OrgMembership, UUID> {
    List<OrgMembership> findByOrganizationId(UUID organizationId);
    List<OrgMembership> findByUserIdAndActiveTrue(UUID userId);
    Optional<OrgMembership> findByOrganizationIdAndUserIdAndActiveTrue(UUID organizationId, UUID userId);
    boolean existsByOrganizationIdAndUserId(UUID organizationId, UUID userId);
}
