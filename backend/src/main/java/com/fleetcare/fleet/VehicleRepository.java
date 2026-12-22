package com.fleetcare.fleet;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID>, JpaSpecificationExecutor<Vehicle> {
    Optional<Vehicle> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Vehicle v WHERE v.id = :id AND v.organizationId = :organizationId")
    Optional<Vehicle> findByIdAndOrganizationIdForUpdate(UUID id, UUID organizationId);

    boolean existsByOrganizationIdAndVinIgnoreCase(UUID organizationId, String vin);

    boolean existsByOrganizationIdAndRegistrationNumberIgnoreCase(UUID organizationId, String registrationNumber);

    List<Vehicle> findByOrganizationIdAndStatusNot(UUID organizationId, VehicleStatus status);

    List<Vehicle> findByOrganizationIdAndCategoryIgnoreCaseAndStatusNot(UUID organizationId, String category, VehicleStatus status);

    long countByOrganizationId(UUID organizationId);

    long countByOrganizationIdAndStatus(UUID organizationId, VehicleStatus status);
}
