package com.fleetcare.technician;

import com.fleetcare.common.audit.AuditService;
import com.fleetcare.common.exception.ConflictException;
import com.fleetcare.common.exception.ResourceNotFoundException;
import com.fleetcare.common.security.TenantContext;
import com.fleetcare.technician.dto.TechnicianDtos.*;
import com.fleetcare.workorder.WorkOrder;
import com.fleetcare.workorder.WorkOrderRepository;
import com.fleetcare.workorder.WorkOrderStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class TechnicianService {

    private static final List<WorkOrderStatus> ACTIVE_STATUSES = List.of(
            WorkOrderStatus.ASSIGNED, WorkOrderStatus.IN_PROGRESS, WorkOrderStatus.WAITING_FOR_PARTS
    );

    private final TechnicianRepository technicianRepository;
    private final WorkOrderRepository workOrderRepository;
    private final WorkOrderAssignmentRepository assignmentRepository;
    private final AuditService auditService;

    public TechnicianService(TechnicianRepository technicianRepository,
                             WorkOrderRepository workOrderRepository,
                             WorkOrderAssignmentRepository assignmentRepository,
                             AuditService auditService) {
        this.technicianRepository = technicianRepository;
        this.workOrderRepository = workOrderRepository;
        this.assignmentRepository = assignmentRepository;
        this.auditService = auditService;
    }

    @Transactional
    public TechnicianResponse create(CreateTechnicianRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        String code = request.employeeCode().trim().toUpperCase();
        if (technicianRepository.existsByOrganizationIdAndEmployeeCodeIgnoreCase(orgId, code)) {
            throw new ConflictException("Technician with employee code '" + code + "' already exists in your organization");
        }
        Technician tech = technicianRepository.save(new Technician(
                orgId, request.userId(), code, request.fullName(), request.email(),
                request.phone(), request.specialization()
        ));
        auditService.record(orgId, TenantContext.currentUserId(), "TECHNICIAN_CREATED", "TECHNICIAN", tech.getId(),
                Map.of("employeeCode", tech.getEmployeeCode()));
        return toResponse(tech, 0L);
    }

    @Transactional(readOnly = true)
    public List<TechnicianResponse> list() {
        UUID orgId = TenantContext.currentOrgId();
        List<Technician> techs = technicianRepository.findByOrganizationIdOrderByFullNameAsc(orgId);
        Map<UUID, Long> workloads = new HashMap<>();
        for (Object[] row : workOrderRepository.countActiveWorkOrdersByTechnician(orgId, ACTIVE_STATUSES)) {
            workloads.put((UUID) row[0], (Long) row[1]);
        }
        return techs.stream()
                .map(t -> toResponse(t, workloads.getOrDefault(t.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public TechnicianResponse getById(UUID id) {
        UUID orgId = TenantContext.currentOrgId();
        Technician tech = technicianRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Technician not found"));
        long workload = workOrderRepository.countByOrganizationIdAndAssignedTechnicianIdAndStatusIn(
                orgId, tech.getId(), ACTIVE_STATUSES
        );
        return toResponse(tech, workload);
    }

    @Transactional
    public TechnicianResponse update(UUID id, UpdateTechnicianRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        Technician tech = technicianRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Technician not found"));
        tech.setFullName(request.fullName());
        tech.setEmail(request.email());
        tech.setPhone(request.phone());
        tech.setSpecialization(request.specialization());
        tech.setActive(request.active());
        tech.setUserId(request.userId());
        Technician saved = technicianRepository.save(tech);
        long workload = workOrderRepository.countByOrganizationIdAndAssignedTechnicianIdAndStatusIn(
                orgId, saved.getId(), ACTIVE_STATUSES
        );
        return toResponse(saved, workload);
    }

    @Transactional(readOnly = true)
    public List<AssignmentHistoryResponse> getAssignmentHistory(UUID technicianId) {
        UUID orgId = TenantContext.currentOrgId();
        Technician tech = technicianRepository.findByIdAndOrganizationId(technicianId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Technician not found"));
        return assignmentRepository.findByOrganizationIdAndTechnicianIdOrderByAssignedAtDesc(orgId, technicianId)
                .stream()
                .map(a -> new AssignmentHistoryResponse(
                        a.getId(), a.getWorkOrderId(), a.getTechnicianId(), tech.getFullName(),
                        a.getAssignedByUserId(), a.getAssignedAt(), a.getUnassignedAt(), a.getNotes()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<WorkOrder> getAssignedWorkOrders(UUID technicianId) {
        UUID orgId = TenantContext.currentOrgId();
        technicianRepository.findByIdAndOrganizationId(technicianId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Technician not found"));
        return workOrderRepository.findByOrganizationIdAndAssignedTechnicianIdOrderByCreatedAtDesc(orgId, technicianId);
    }

    private TechnicianResponse toResponse(Technician t, long activeWorkOrderCount) {
        return new TechnicianResponse(
                t.getId(), t.getUserId(), t.getEmployeeCode(), t.getFullName(),
                t.getEmail(), t.getPhone(), t.getSpecialization(), t.isActive(),
                activeWorkOrderCount, t.getCreatedAt()
        );
    }
}
