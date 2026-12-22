package com.fleetcare.fleet;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OdometerReadingRepository extends JpaRepository<OdometerReading, UUID> {
    Page<OdometerReading> findByOrganizationIdAndVehicleIdOrderByRecordedAtDesc(
            UUID organizationId, UUID vehicleId, Pageable pageable
    );
}
