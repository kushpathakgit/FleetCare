package com.fleetcare.inspection;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface InspectionReportRepository extends JpaRepository<InspectionReport, UUID> {
    Page<InspectionReport> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId, Pageable pageable);
    Page<InspectionReport> findByOrganizationIdAndVehicleIdOrderByCreatedAtDesc(UUID organizationId, UUID vehicleId, Pageable pageable);
    Optional<InspectionReport> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
