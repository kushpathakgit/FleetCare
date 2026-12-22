package com.fleetcare.workorder;

import com.fleetcare.analytics.DashboardCacheService;
import com.fleetcare.common.audit.AuditService;
import com.fleetcare.common.exception.BadRequestException;
import com.fleetcare.common.exception.ConflictException;
import com.fleetcare.common.exception.ResourceNotFoundException;
import com.fleetcare.common.security.TenantContext;
import com.fleetcare.common.util.PageResponse;
import com.fleetcare.fleet.Vehicle;
import com.fleetcare.fleet.VehicleRepository;
import com.fleetcare.fleet.VehicleStatus;
import com.fleetcare.maintenance.MaintenanceDueStatus;
import com.fleetcare.maintenance.MaintenancePlan;
import com.fleetcare.maintenance.MaintenancePlanRepository;
import com.fleetcare.maintenance.VehicleMaintenanceState;
import com.fleetcare.maintenance.VehicleMaintenanceStateRepository;
import com.fleetcare.messaging.events.DomainEventTypes;
import com.fleetcare.messaging.outbox.OutboxService;
import com.fleetcare.technician.Technician;
import com.fleetcare.technician.TechnicianRepository;
import com.fleetcare.technician.WorkOrderAssignment;
import com.fleetcare.technician.WorkOrderAssignmentRepository;
import com.fleetcare.workorder.dto.WorkOrderDtos.*;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.util.*;

@Service
public class WorkOrderService {

    private final WorkOrderRepository workOrderRepository;
    private final WorkOrderPartRepository partRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final VehicleRepository vehicleRepository;
    private final TechnicianRepository technicianRepository;
    private final WorkOrderAssignmentRepository assignmentRepository;
    private final MaintenancePlanRepository maintenancePlanRepository;
    private final VehicleMaintenanceStateRepository maintenanceStateRepository;
    private final WorkOrderStateMachine stateMachine;
    private final OutboxService outboxService;
    private final DashboardCacheService dashboardCacheService;
    private final AuditService auditService;
    private final String workOrdersTopic;

    public WorkOrderService(WorkOrderRepository workOrderRepository,
                            WorkOrderPartRepository partRepository,
                            MaintenanceRecordRepository maintenanceRecordRepository,
                            VehicleRepository vehicleRepository,
                            TechnicianRepository technicianRepository,
                            WorkOrderAssignmentRepository assignmentRepository,
                            MaintenancePlanRepository maintenancePlanRepository,
                            VehicleMaintenanceStateRepository maintenanceStateRepository,
                            WorkOrderStateMachine stateMachine,
                            OutboxService outboxService,
                            DashboardCacheService dashboardCacheService,
                            AuditService auditService,
                            @Value("${fleetcare.kafka.topics.work-orders:fleetcare.work-orders}") String workOrdersTopic) {
        this.workOrderRepository = workOrderRepository;
        this.partRepository = partRepository;
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.vehicleRepository = vehicleRepository;
        this.technicianRepository = technicianRepository;
        this.assignmentRepository = assignmentRepository;
        this.maintenancePlanRepository = maintenancePlanRepository;
        this.maintenanceStateRepository = maintenanceStateRepository;
        this.stateMachine = stateMachine;
        this.outboxService = outboxService;
        this.dashboardCacheService = dashboardCacheService;
        this.auditService = auditService;
        this.workOrdersTopic = workOrdersTopic;
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public WorkOrderResponse createPreventiveInNewTx(UUID orgId, UUID actorUserId, CreateWorkOrderRequest request) {
        return createInternal(orgId, actorUserId, request);
    }

    @Transactional
    public WorkOrderResponse create(CreateWorkOrderRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        UUID userId = TenantContext.currentUserId();
        return createInternal(orgId, userId, request);
    }

    @Transactional(readOnly = true)
    public boolean existsActivePreventiveWorkOrder(UUID maintenancePlanId, UUID vehicleId, String occurrenceKey) {
        return workOrderRepository.existsByMaintenancePlanIdAndVehicleIdAndMaintenanceOccurrenceKeyAndStatusNot(
                maintenancePlanId, vehicleId, occurrenceKey, WorkOrderStatus.CANCELLED
        );
    }

    @Transactional
    public WorkOrderResponse createInternal(UUID orgId, UUID actorUserId, CreateWorkOrderRequest request) {
        Vehicle vehicle = vehicleRepository.findByIdAndOrganizationId(request.vehicleId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found in your organization"));

        if (request.maintenancePlanId() != null) {
            maintenancePlanRepository.findByIdAndOrganizationId(request.maintenancePlanId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Maintenance plan not found in your organization"));
        }

        if (request.maintenanceOccurrenceKey() != null && request.maintenancePlanId() != null) {
            boolean duplicate = workOrderRepository
                    .existsByMaintenancePlanIdAndVehicleIdAndMaintenanceOccurrenceKeyAndStatusNot(
                            request.maintenancePlanId(), vehicle.getId(),
                            request.maintenanceOccurrenceKey(), WorkOrderStatus.CANCELLED
                    );
            if (duplicate) {
                throw new ConflictException("A work order already exists for this maintenance occurrence");
            }
        }

        String woNumber = generateWorkOrderNumber();
        WorkOrder workOrder = workOrderRepository.save(new WorkOrder(
                orgId, woNumber, vehicle.getId(), request.maintenancePlanId(), actorUserId,
                request.title(), request.description(), request.priority(), request.sourceType(),
                request.maintenanceOccurrenceKey(), request.estimatedCost(), request.dueDate()
        ));

        outboxService.enqueue(orgId, "WORK_ORDER", workOrder.getId(),
                DomainEventTypes.WORK_ORDER_CREATED, workOrdersTopic,
                Map.of(
                        "workOrderId", workOrder.getId().toString(),
                        "workOrderNumber", workOrder.getWorkOrderNumber(),
                        "vehicleId", vehicle.getId().toString(),
                        "vehicleRegistration", vehicle.getRegistrationNumber(),
                        "title", workOrder.getTitle(),
                        "priority", workOrder.getPriority().name(),
                        "sourceType", workOrder.getSourceType().name()
                ));

        auditService.record(orgId, actorUserId, "WORK_ORDER_CREATED", "WORK_ORDER", workOrder.getId(),
                Map.of("number", workOrder.getWorkOrderNumber(), "vehicleId", vehicle.getId().toString()));

        evictDashboardAfterCommit(orgId);
        return toResponse(workOrder, vehicle, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<WorkOrderResponse> search(WorkOrderStatus status, WorkOrderPriority priority,
                                                  UUID vehicleId, UUID technicianId, String query, Pageable pageable) {
        UUID orgId = TenantContext.currentOrgId();
        Specification<WorkOrder> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("organizationId"), orgId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            if (vehicleId != null) {
                predicates.add(cb.equal(root.get("vehicleId"), vehicleId));
            }
            if (technicianId != null) {
                predicates.add(cb.equal(root.get("assignedTechnicianId"), technicianId));
            }
            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("workOrderNumber")), pattern),
                        cb.like(cb.lower(root.get("title")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<WorkOrder> page = workOrderRepository.findAll(spec, pageable);
        Map<UUID, Vehicle> vehicles = loadVehicles(page.getContent(), orgId);
        Map<UUID, Technician> techs = loadTechnicians(page.getContent(), orgId);

        return PageResponse.from(page, wo -> toResponse(wo,
                vehicles.get(wo.getVehicleId()),
                wo.getAssignedTechnicianId() == null ? null : techs.get(wo.getAssignedTechnicianId())));
    }

    @Transactional(readOnly = true)
    public WorkOrderDetailResponse getDetail(UUID workOrderId) {
        UUID orgId = TenantContext.currentOrgId();
        WorkOrder wo = findScoped(workOrderId, orgId);
        Vehicle vehicle = vehicleRepository.findByIdAndOrganizationId(wo.getVehicleId(), orgId).orElse(null);
        Technician tech = wo.getAssignedTechnicianId() == null ? null :
                technicianRepository.findByIdAndOrganizationId(wo.getAssignedTechnicianId(), orgId).orElse(null);
        List<PartResponse> parts = partRepository
                .findByOrganizationIdAndWorkOrderIdOrderByCreatedAtAsc(orgId, wo.getId())
                .stream().map(this::toPartResponse).toList();
        return new WorkOrderDetailResponse(toResponse(wo, vehicle, tech), parts);
    }

    @Transactional
    public WorkOrderResponse update(UUID workOrderId, UpdateWorkOrderRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        WorkOrder wo = findScoped(workOrderId, orgId);
        checkVersion(wo, request.version());
        if (wo.getStatus() == WorkOrderStatus.COMPLETED || wo.getStatus() == WorkOrderStatus.CANCELLED) {
            throw new ConflictException("Cannot edit a " + wo.getStatus() + " work order");
        }
        wo.setTitle(request.title());
        wo.setDescription(request.description());
        wo.setPriority(request.priority());
        wo.setRepairNotes(request.repairNotes());
        wo.setEstimatedCost(request.estimatedCost());
        wo.setDueDate(request.dueDate());
        WorkOrder saved = workOrderRepository.save(wo);
        return enrich(saved, orgId);
    }

    @Transactional
    public WorkOrderResponse assignTechnician(UUID workOrderId, AssignTechnicianRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        WorkOrder wo = findScoped(workOrderId, orgId);
        checkVersion(wo, request.version());

        Technician tech = technicianRepository.findByIdAndOrganizationId(request.technicianId(), orgId)
                .filter(Technician::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Active technician not found in your organization"));

        if (wo.getStatus() == WorkOrderStatus.COMPLETED || wo.getStatus() == WorkOrderStatus.CANCELLED) {
            throw new ConflictException("Cannot assign technician to a " + wo.getStatus() + " work order");
        }

        // Advance CREATED -> TRIAGED -> ASSIGNED automatically only from TRIAGED; reject invalid jumps otherwise
        if (wo.getStatus() == WorkOrderStatus.TRIAGED) {
            stateMachine.validateTransition(wo.getStatus(), WorkOrderStatus.ASSIGNED);
            wo.setStatus(WorkOrderStatus.ASSIGNED);
        } else if (wo.getStatus() != WorkOrderStatus.ASSIGNED && wo.getStatus() != WorkOrderStatus.IN_PROGRESS
                && wo.getStatus() != WorkOrderStatus.WAITING_FOR_PARTS) {
            throw new ConflictException("Work order must be TRIAGED before assigning a technician (current status: " + wo.getStatus() + ")");
        }

        assignmentRepository.findByOrganizationIdAndWorkOrderIdAndUnassignedAtIsNull(orgId, wo.getId())
                .forEach(a -> {
                    a.unassign();
                    assignmentRepository.save(a);
                });

        assignmentRepository.save(new WorkOrderAssignment(
                orgId, wo.getId(), tech.getId(), TenantContext.currentUserId(), request.notes()
        ));

        wo.setAssignedTechnicianId(tech.getId());
        WorkOrder saved = workOrderRepository.save(wo);

        auditService.record(orgId, TenantContext.currentUserId(), "WORK_ORDER_ASSIGNED", "WORK_ORDER", saved.getId(),
                Map.of("technicianId", tech.getId().toString(), "technicianName", tech.getFullName()));
        evictDashboardAfterCommit(orgId);
        return enrich(saved, orgId);
    }

    @Transactional
    public WorkOrderResponse transitionStatus(UUID workOrderId, TransitionStatusRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        WorkOrder wo = findScoped(workOrderId, orgId);
        checkVersion(wo, request.version());

        if (request.targetStatus() == WorkOrderStatus.COMPLETED) {
            throw new BadRequestException("Use POST /api/v1/work-orders/{id}/complete to complete a work order");
        }
        if (request.targetStatus() == WorkOrderStatus.ASSIGNED && wo.getAssignedTechnicianId() == null) {
            throw new ConflictException("Assign a technician via POST /assign before moving to ASSIGNED");
        }

        stateMachine.validateTransition(wo.getStatus(), request.targetStatus());
        WorkOrderStatus previous = wo.getStatus();
        wo.setStatus(request.targetStatus());

        if (request.notes() != null && !request.notes().isBlank()) {
            String existing = wo.getRepairNotes() == null ? "" : wo.getRepairNotes() + "\n";
            wo.setRepairNotes(existing + "[" + request.targetStatus() + "] " + request.notes().trim());
        }

        if (request.targetStatus() == WorkOrderStatus.IN_PROGRESS) {
            if (wo.getStartedAt() == null) {
                wo.setStartedAt(Instant.now());
            }
            Vehicle vehicle = vehicleRepository.findByIdAndOrganizationId(wo.getVehicleId(), orgId).orElse(null);
            if (vehicle != null && vehicle.getStatus() == VehicleStatus.ACTIVE) {
                vehicle.setStatus(VehicleStatus.IN_MAINTENANCE);
                vehicleRepository.save(vehicle);
            }
        }

        WorkOrder saved = workOrderRepository.save(wo);
        auditService.record(orgId, TenantContext.currentUserId(), "WORK_ORDER_STATUS_CHANGED", "WORK_ORDER", saved.getId(),
                Map.of("from", previous.name(), "to", request.targetStatus().name()));
        evictDashboardAfterCommit(orgId);
        return enrich(saved, orgId);
    }

    @Transactional
    public PartResponse addPart(UUID workOrderId, AddPartRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        WorkOrder wo = findScoped(workOrderId, orgId);
        if (wo.getStatus() == WorkOrderStatus.COMPLETED || wo.getStatus() == WorkOrderStatus.CANCELLED) {
            throw new ConflictException("Cannot add parts to a " + wo.getStatus() + " work order");
        }
        WorkOrderPart part = partRepository.save(new WorkOrderPart(
                orgId, wo.getId(), request.partName(), request.partNumber(),
                request.quantity(), request.unitCost(), request.notes()
        ));
        return toPartResponse(part);
    }

    /**
     * Atomically completes a work order:
     * 1. Validates transition IN_PROGRESS -> COMPLETED.
     * 2. Creates immutable MaintenanceRecord.
     * 3. Updates Vehicle last service date/km & returns status to ACTIVE.
     * 4. Resets linked VehicleMaintenanceState (if preventive maintenance).
     * 5. Enqueues WORK_ORDER_COMPLETED into outbox_events in the same DB transaction.
     */
    @Transactional
    public WorkOrderResponse complete(UUID workOrderId, CompleteWorkOrderRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        WorkOrder wo = findScoped(workOrderId, orgId);
        checkVersion(wo, request.version());

        stateMachine.validateTransition(wo.getStatus(), WorkOrderStatus.COMPLETED);

        Vehicle vehicle = vehicleRepository.findByIdAndOrganizationIdForUpdate(wo.getVehicleId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));

        BigDecimal completionOdometer = request.odometerKm() != null ? request.odometerKm() : vehicle.getCurrentOdometerKm();
        if (completionOdometer.compareTo(vehicle.getCurrentOdometerKm()) < 0) {
            throw new BadRequestException("Completion odometer cannot be less than vehicle current odometer ("
                    + vehicle.getCurrentOdometerKm() + " km)");
        }

        BigDecimal partsTotal = partRepository.findByOrganizationIdAndWorkOrderIdOrderByCreatedAtAsc(orgId, wo.getId())
                .stream().map(WorkOrderPart::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal finalCost = request.actualCost() != null ? request.actualCost() : partsTotal;

        LocalDate today = LocalDate.now();
        wo.setStatus(WorkOrderStatus.COMPLETED);
        wo.setCompletedAt(Instant.now());
        wo.setOdometerAtCompletionKm(completionOdometer);
        wo.setActualCost(finalCost);
        if (request.repairNotes() != null && !request.repairNotes().isBlank()) {
            wo.setRepairNotes(request.repairNotes().trim());
        }
        WorkOrder saved = workOrderRepository.save(wo);

        // Create immutable maintenance record
        String summary = (wo.getRepairNotes() != null && !wo.getRepairNotes().isBlank())
                ? wo.getTitle() + " - " + wo.getRepairNotes()
                : wo.getTitle();
        maintenanceRecordRepository.save(new MaintenanceRecord(
                orgId, vehicle.getId(), saved.getId(), saved.getMaintenancePlanId(),
                saved.getAssignedTechnicianId(), today, completionOdometer, summary, finalCost
        ));

        // Update vehicle service state
        vehicle.setCurrentOdometerKm(completionOdometer);
        vehicle.setLastServiceDate(today);
        vehicle.setLastServiceKm(completionOdometer);
        if (vehicle.getStatus() == VehicleStatus.IN_MAINTENANCE) {
            vehicle.setStatus(VehicleStatus.ACTIVE);
        }
        vehicleRepository.save(vehicle);

        // Reset linked preventive maintenance state if applicable
        if (saved.getMaintenancePlanId() != null) {
            MaintenancePlan plan = maintenancePlanRepository
                    .findByIdAndOrganizationId(saved.getMaintenancePlanId(), orgId).orElse(null);
            if (plan != null) {
                VehicleMaintenanceState state = maintenanceStateRepository
                        .findByVehicleIdAndMaintenancePlanId(vehicle.getId(), plan.getId())
                        .orElseGet(() -> new VehicleMaintenanceState(orgId, vehicle.getId(), plan.getId(), today, completionOdometer));
                state.setLastCompletedDate(today);
                state.setLastCompletedKm(completionOdometer);
                state.setNextDueDate(plan.getIntervalMonths() != null ? today.plusMonths(plan.getIntervalMonths()) : null);
                state.setNextDueKm(plan.getIntervalKm() != null ? completionOdometer.add(plan.getIntervalKm()) : null);
                state.setStatus(MaintenanceDueStatus.OK);
                state.setLastEvaluatedAt(Instant.now());
                maintenanceStateRepository.save(state);
            }
        }

        // Write outbox event atomically inside the same PostgreSQL transaction
        outboxService.enqueue(orgId, "WORK_ORDER", saved.getId(),
                DomainEventTypes.WORK_ORDER_COMPLETED, workOrdersTopic,
                Map.of(
                        "workOrderId", saved.getId().toString(),
                        "workOrderNumber", saved.getWorkOrderNumber(),
                        "vehicleId", vehicle.getId().toString(),
                        "vehicleRegistration", vehicle.getRegistrationNumber(),
                        "actualCost", finalCost.toPlainString(),
                        "odometerKm", completionOdometer.toPlainString(),
                        "completedAt", saved.getCompletedAt().toString()
                ));

        auditService.record(orgId, TenantContext.currentUserId(), "WORK_ORDER_COMPLETED", "WORK_ORDER", saved.getId(),
                Map.of("actualCost", finalCost.toPlainString(), "odometerKm", completionOdometer.toPlainString()));

        evictDashboardAfterCommit(orgId);
        return enrich(saved, orgId);
    }

    @Transactional(readOnly = true)
    public PageResponse<MaintenanceRecordResponse> getMaintenanceHistory(UUID vehicleId, Pageable pageable) {
        UUID orgId = TenantContext.currentOrgId();
        Page<MaintenanceRecord> page = vehicleId == null
                ? maintenanceRecordRepository.findByOrganizationIdOrderByServiceDateDesc(orgId, pageable)
                : maintenanceRecordRepository.findByOrganizationIdAndVehicleIdOrderByServiceDateDesc(orgId, vehicleId, pageable);
        return PageResponse.from(page, r -> new MaintenanceRecordResponse(
                r.getId(), r.getVehicleId(), r.getWorkOrderId(), r.getMaintenancePlanId(),
                r.getTechnicianId(), r.getServiceDate(), r.getOdometerKm(), r.getSummary(),
                r.getTotalCost(), r.getCreatedAt()
        ));
    }

    private WorkOrder findScoped(UUID workOrderId, UUID orgId) {
        return workOrderRepository.findByIdAndOrganizationId(workOrderId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Work order not found"));
    }

    private void checkVersion(WorkOrder wo, Long expectedVersion) {
        if (expectedVersion != null && !expectedVersion.equals(wo.getVersion())) {
            throw new ConflictException("Work order was modified concurrently by another user. Please refresh and retry.");
        }
    }

    private void evictDashboardAfterCommit(UUID orgId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dashboardCacheService.evict(orgId);
                }
            });
        } else {
            dashboardCacheService.evict(orgId);
        }
    }

    private String generateWorkOrderNumber() {
        String shortId = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "WO-" + Year.now().getValue() + "-" + shortId;
    }

    private WorkOrderResponse enrich(WorkOrder wo, UUID orgId) {
        Vehicle v = vehicleRepository.findByIdAndOrganizationId(wo.getVehicleId(), orgId).orElse(null);
        Technician t = wo.getAssignedTechnicianId() == null ? null :
                technicianRepository.findByIdAndOrganizationId(wo.getAssignedTechnicianId(), orgId).orElse(null);
        return toResponse(wo, v, t);
    }

    private Map<UUID, Vehicle> loadVehicles(List<WorkOrder> orders, UUID orgId) {
        Set<UUID> ids = new HashSet<>();
        orders.forEach(o -> ids.add(o.getVehicleId()));
        Map<UUID, Vehicle> map = new HashMap<>();
        vehicleRepository.findAllById(ids).stream()
                .filter(v -> v.getOrganizationId().equals(orgId))
                .forEach(v -> map.put(v.getId(), v));
        return map;
    }

    private Map<UUID, Technician> loadTechnicians(List<WorkOrder> orders, UUID orgId) {
        Set<UUID> ids = new HashSet<>();
        orders.stream().map(WorkOrder::getAssignedTechnicianId).filter(Objects::nonNull).forEach(ids::add);
        Map<UUID, Technician> map = new HashMap<>();
        technicianRepository.findAllById(ids).stream()
                .filter(t -> t.getOrganizationId().equals(orgId))
                .forEach(t -> map.put(t.getId(), t));
        return map;
    }

    private WorkOrderResponse toResponse(WorkOrder wo, Vehicle v, Technician t) {
        return new WorkOrderResponse(
                wo.getId(), wo.getWorkOrderNumber(), wo.getVehicleId(),
                v == null ? "" : v.getRegistrationNumber(),
                v == null ? "" : (v.getMake() + " " + v.getModel()),
                wo.getMaintenancePlanId(),
                wo.getAssignedTechnicianId(),
                t == null ? null : t.getFullName(),
                wo.getTitle(), wo.getDescription(), wo.getStatus(),
                stateMachine.allowedNextStates(wo.getStatus()),
                wo.getPriority(), wo.getSourceType(), wo.getRepairNotes(),
                wo.getEstimatedCost(), wo.getActualCost(), wo.getDueDate(),
                wo.getStartedAt(), wo.getCompletedAt(), wo.getOdometerAtCompletionKm(),
                wo.getVersion(), wo.getCreatedAt(), wo.getUpdatedAt()
        );
    }

    private PartResponse toPartResponse(WorkOrderPart p) {
        return new PartResponse(
                p.getId(), p.getPartName(), p.getPartNumber(), p.getQuantity(),
                p.getUnitCost(), p.lineTotal(), p.getNotes(), p.getCreatedAt()
        );
    }
}
