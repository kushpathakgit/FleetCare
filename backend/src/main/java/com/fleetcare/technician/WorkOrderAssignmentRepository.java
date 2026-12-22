package com.fleetcare.technician;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkOrderAssignmentRepository extends JpaRepository<WorkOrderAssignment, UUID> {
    List<WorkOrderAssignment> findByOrganizationIdAndWorkOrderIdOrderByAssignedAtDesc(UUID organizationId, UUID workOrderId);
    List<WorkOrderAssignment> findByOrganizationIdAndTechnicianIdOrderByAssignedAtDesc(UUID organizationId, UUID technicianId);
    List<WorkOrderAssignment> findByOrganizationIdAndWorkOrderIdAndUnassignedAtIsNull(UUID organizationId, UUID workOrderId);
}
