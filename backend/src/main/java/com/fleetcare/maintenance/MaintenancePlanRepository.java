package com.fleetcare.maintenance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MaintenancePlanRepository extends JpaRepository<MaintenancePlan, UUID> {
    List<MaintenancePlan> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
    List<MaintenancePlan> findByActiveTrue();
    List<MaintenancePlan> findByOrganizationIdAndActiveTrue(UUID organizationId);
    Optional<MaintenancePlan> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
