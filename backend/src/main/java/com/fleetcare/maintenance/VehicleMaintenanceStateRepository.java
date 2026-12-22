package com.fleetcare.maintenance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleMaintenanceStateRepository extends JpaRepository<VehicleMaintenanceState, UUID> {
    Optional<VehicleMaintenanceState> findByVehicleIdAndMaintenancePlanId(UUID vehicleId, UUID maintenancePlanId);
    List<VehicleMaintenanceState> findByOrganizationIdOrderByNextDueDateAsc(UUID organizationId);
    List<VehicleMaintenanceState> findByOrganizationIdAndVehicleId(UUID organizationId, UUID vehicleId);
    long countByOrganizationIdAndStatus(UUID organizationId, MaintenanceDueStatus status);

    @Query("SELECT COUNT(DISTINCT s.vehicleId) FROM VehicleMaintenanceState s WHERE s.organizationId = :orgId AND s.status IN :statuses")
    long countDistinctVehiclesByStatusIn(UUID orgId, Collection<MaintenanceDueStatus> statuses);
}
