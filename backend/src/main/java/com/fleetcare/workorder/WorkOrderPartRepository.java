package com.fleetcare.workorder;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkOrderPartRepository extends JpaRepository<WorkOrderPart, UUID> {
    List<WorkOrderPart> findByOrganizationIdAndWorkOrderIdOrderByCreatedAtAsc(UUID organizationId, UUID workOrderId);
}
