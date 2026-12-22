package com.fleetcare.technician;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TechnicianRepository extends JpaRepository<Technician, UUID> {
    List<Technician> findByOrganizationIdOrderByFullNameAsc(UUID organizationId);
    List<Technician> findByOrganizationIdAndActiveTrueOrderByFullNameAsc(UUID organizationId);
    Optional<Technician> findByIdAndOrganizationId(UUID id, UUID organizationId);
    boolean existsByOrganizationIdAndEmployeeCodeIgnoreCase(UUID organizationId, String employeeCode);
}
