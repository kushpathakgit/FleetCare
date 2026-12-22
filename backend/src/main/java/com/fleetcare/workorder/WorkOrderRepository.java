package com.fleetcare.workorder;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, UUID>, JpaSpecificationExecutor<WorkOrder> {
    Optional<WorkOrder> findByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByMaintenancePlanIdAndVehicleIdAndMaintenanceOccurrenceKeyAndStatusNot(
            UUID maintenancePlanId, UUID vehicleId, String occurrenceKey, WorkOrderStatus excludedStatus
    );

    long countByOrganizationIdAndStatusIn(UUID organizationId, Collection<WorkOrderStatus> statuses);

    long countByOrganizationIdAndStatus(UUID organizationId, WorkOrderStatus status);

    long countByOrganizationIdAndAssignedTechnicianIdAndStatusIn(
            UUID organizationId, UUID technicianId, Collection<WorkOrderStatus> statuses
    );

    List<WorkOrder> findByOrganizationIdAndAssignedTechnicianIdOrderByCreatedAtDesc(UUID organizationId, UUID technicianId);

    @Query("""
            SELECT w.assignedTechnicianId, COUNT(w)
            FROM WorkOrder w
            WHERE w.organizationId = :orgId
              AND w.assignedTechnicianId IS NOT NULL
              AND w.status IN :activeStatuses
            GROUP BY w.assignedTechnicianId
            """)
    List<Object[]> countActiveWorkOrdersByTechnician(UUID orgId, Collection<WorkOrderStatus> activeStatuses);
}
