package com.fleetcare.maintenance;

import com.fleetcare.common.audit.AuditService;
import com.fleetcare.common.exception.BadRequestException;
import com.fleetcare.common.exception.ConflictException;
import com.fleetcare.common.exception.ResourceNotFoundException;
import com.fleetcare.common.security.TenantContext;
import com.fleetcare.fleet.Vehicle;
import com.fleetcare.fleet.VehicleRepository;
import com.fleetcare.fleet.VehicleStatus;
import com.fleetcare.maintenance.dto.MaintenanceDtos.*;
import com.fleetcare.messaging.events.DomainEventTypes;
import com.fleetcare.messaging.outbox.OutboxService;
import com.fleetcare.workorder.WorkOrderService;
import com.fleetcare.workorder.WorkOrderSourceType;
import com.fleetcare.workorder.dto.WorkOrderDtos.CreateWorkOrderRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class MaintenanceEngineService {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceEngineService.class);

    private final MaintenancePlanRepository planRepository;
    private final VehicleMaintenanceStateRepository stateRepository;
    private final VehicleRepository vehicleRepository;
    private final MaintenanceDueCalculator calculator;
    private final WorkOrderService workOrderService;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final String maintenanceTopic;
    private final int upcomingDaysThreshold;
    private final BigDecimal upcomingKmThreshold;

    public MaintenanceEngineService(MaintenancePlanRepository planRepository,
                                    VehicleMaintenanceStateRepository stateRepository,
                                    VehicleRepository vehicleRepository,
                                    MaintenanceDueCalculator calculator,
                                    WorkOrderService workOrderService,
                                    OutboxService outboxService,
                                    AuditService auditService,
                                    @Value("${fleetcare.kafka.topics.maintenance:fleetcare.maintenance}") String maintenanceTopic,
                                    @Value("${fleetcare.maintenance.upcoming-days-threshold:14}") int upcomingDaysThreshold,
                                    @Value("${fleetcare.maintenance.upcoming-km-threshold:1000}") BigDecimal upcomingKmThreshold) {
        this.planRepository = planRepository;
        this.stateRepository = stateRepository;
        this.vehicleRepository = vehicleRepository;
        this.calculator = calculator;
        this.workOrderService = workOrderService;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.maintenanceTopic = maintenanceTopic;
        this.upcomingDaysThreshold = upcomingDaysThreshold;
        this.upcomingKmThreshold = upcomingKmThreshold;
    }

    @Transactional
    public MaintenancePlanResponse createPlan(CreateMaintenancePlanRequest request) {
        validateIntervals(request.intervalKm(), request.intervalMonths());
        UUID orgId = TenantContext.currentOrgId();

        if (request.vehicleId() != null) {
            vehicleRepository.findByIdAndOrganizationId(request.vehicleId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found in your organization"));
        }

        MaintenancePlan plan = planRepository.save(new MaintenancePlan(
                orgId, request.name(), request.description(), request.category(),
                request.vehicleId(), request.intervalKm(), request.intervalMonths(), request.priority()
        ));

        auditService.record(orgId, TenantContext.currentUserId(), "MAINTENANCE_PLAN_CREATED", "MAINTENANCE_PLAN", plan.getId(),
                Map.of("name", plan.getName()));

        return toPlanResponse(plan);
    }

    @Transactional(readOnly = true)
    public List<MaintenancePlanResponse> listPlans() {
        return planRepository.findByOrganizationIdOrderByCreatedAtDesc(TenantContext.currentOrgId())
                .stream().map(this::toPlanResponse).toList();
    }

    @Transactional
    public MaintenancePlanResponse updatePlan(UUID planId, UpdateMaintenancePlanRequest request) {
        validateIntervals(request.intervalKm(), request.intervalMonths());
        UUID orgId = TenantContext.currentOrgId();
        MaintenancePlan plan = planRepository.findByIdAndOrganizationId(planId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance plan not found"));
        plan.setName(request.name());
        plan.setDescription(request.description());
        plan.setCategory(request.category());
        plan.setIntervalKm(request.intervalKm());
        plan.setIntervalMonths(request.intervalMonths());
        plan.setPriority(request.priority());
        plan.setActive(request.active());
        return toPlanResponse(planRepository.save(plan));
    }

    @Transactional(readOnly = true)
    public List<MaintenanceStateResponse> listSchedules(MaintenanceDueStatus statusFilter) {
        UUID orgId = TenantContext.currentOrgId();
        List<VehicleMaintenanceState> states = stateRepository.findByOrganizationIdOrderByNextDueDateAsc(orgId);
        if (statusFilter != null) {
            states = states.stream().filter(s -> s.getStatus() == statusFilter).toList();
        }
        Map<UUID, Vehicle> vehicles = new HashMap<>();
        vehicleRepository.findByOrganizationIdAndStatusNot(orgId, VehicleStatus.DECOMMISSIONED)
                .forEach(v -> vehicles.put(v.getId(), v));
        Map<UUID, MaintenancePlan> plans = new HashMap<>();
        planRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId).forEach(p -> plans.put(p.getId(), p));

        return states.stream()
                .map(s -> {
                    Vehicle v = vehicles.get(s.getVehicleId());
                    MaintenancePlan p = plans.get(s.getMaintenancePlanId());
                    return new MaintenanceStateResponse(
                            s.getId(), s.getVehicleId(),
                            v == null ? "" : v.getRegistrationNumber(),
                            v == null ? "" : (v.getMake() + " " + v.getModel()),
                            v == null ? BigDecimal.ZERO : v.getCurrentOdometerKm(),
                            s.getMaintenancePlanId(),
                            p == null ? "" : p.getName(),
                            p == null ? null : p.getPriority(),
                            s.getLastCompletedDate(), s.getLastCompletedKm(),
                            s.getNextDueDate(), s.getNextDueKm(),
                            s.getStatus(), s.getLastEvaluatedAt()
                    );
                })
                .toList();
    }

    @Transactional
    public MaintenanceCheckSummary runCheckForCurrentOrg() {
        return runCheckForOrganization(TenantContext.currentOrgId(), TenantContext.currentUserId(), LocalDate.now());
    }

    @Transactional
    public MaintenanceCheckSummary runCheckForOrganization(UUID orgId, UUID actorUserId, LocalDate today) {
        List<MaintenancePlan> plans = planRepository.findByOrganizationIdAndActiveTrue(orgId);
        int evaluated = 0;
        int dueCount = 0;
        int overdueCount = 0;
        int created = 0;
        int skipped = 0;

        for (MaintenancePlan plan : plans) {
            List<Vehicle> targets = resolveVehiclesForPlan(plan);
            for (Vehicle vehicle : targets) {
                evaluated++;
                VehicleMaintenanceState state = stateRepository
                        .findByVehicleIdAndMaintenancePlanId(vehicle.getId(), plan.getId())
                        .orElseGet(() -> {
                            LocalDate baseDate = vehicle.getLastServiceDate() != null
                                    ? vehicle.getLastServiceDate()
                                    : vehicle.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
                            BigDecimal baseKm = vehicle.getLastServiceKm() != null
                                    ? vehicle.getLastServiceKm()
                                    : BigDecimal.ZERO;
                            return new VehicleMaintenanceState(orgId, vehicle.getId(), plan.getId(), baseDate, baseKm);
                        });

                MaintenanceDueStatus previousStatus = state.getStatus();
                MaintenanceDueCalculator.DueCalculationResult result = calculator.evaluate(
                        today,
                        vehicle.getCurrentOdometerKm(),
                        state.getLastCompletedDate(),
                        state.getLastCompletedKm(),
                        plan.getIntervalMonths(),
                        plan.getIntervalKm(),
                        upcomingDaysThreshold,
                        upcomingKmThreshold
                );

                state.setNextDueDate(result.nextDueDate());
                state.setNextDueKm(result.nextDueKm());
                state.setStatus(result.status());
                state.setLastEvaluatedAt(Instant.now());
                stateRepository.save(state);

                if (result.status() == MaintenanceDueStatus.DUE) {
                    dueCount++;
                } else if (result.status() == MaintenanceDueStatus.OVERDUE) {
                    overdueCount++;
                }

                if (result.status() == MaintenanceDueStatus.DUE || result.status() == MaintenanceDueStatus.OVERDUE) {
                    String occurrenceKey = calculator.buildOccurrenceKey(result.nextDueDate(), result.nextDueKm(), result.status());
                    if (workOrderService.existsActivePreventiveWorkOrder(plan.getId(), vehicle.getId(), occurrenceKey)) {
                        skipped++;
                        log.debug("Skipped duplicate preventive WO for plan={} vehicle={} occurrence={}",
                                plan.getId(), vehicle.getId(), occurrenceKey);
                        continue;
                    }
                    // Create preventive WO in a separate REQUIRES_NEW tx so a concurrent unique-index conflict
                    // never marks the outer maintenance evaluation transaction rollback-only.
                    try {
                        workOrderService.createPreventiveInNewTx(orgId, actorUserId, new CreateWorkOrderRequest(
                                vehicle.getId(),
                                plan.getId(),
                                "Preventive Maintenance: " + plan.getName(),
                                "Auto-generated preventive maintenance work order for " + vehicle.getRegistrationNumber()
                                        + " (status: " + result.status() + ").",
                                plan.getPriority(),
                                WorkOrderSourceType.PREVENTIVE,
                                occurrenceKey,
                                null,
                                result.nextDueDate() != null ? result.nextDueDate() : today
                        ));
                        created++;

                        if (previousStatus != result.status()) {
                            outboxService.enqueue(orgId, "MAINTENANCE_PLAN", plan.getId(),
                                    DomainEventTypes.MAINTENANCE_DUE, maintenanceTopic,
                                    Map.of(
                                            "planId", plan.getId().toString(),
                                            "planName", plan.getName(),
                                            "vehicleId", vehicle.getId().toString(),
                                            "vehicleRegistration", vehicle.getRegistrationNumber(),
                                            "status", result.status().name(),
                                            "nextDueDate", result.nextDueDate() == null ? "" : result.nextDueDate().toString(),
                                            "nextDueKm", result.nextDueKm() == null ? "" : result.nextDueKm().toPlainString()
                                    ));
                        }
                    } catch (ConflictException | org.springframework.dao.DataIntegrityViolationException ex) {
                        skipped++;
                        log.debug("Skipped concurrent duplicate preventive WO for plan={} vehicle={} occurrence={}",
                                plan.getId(), vehicle.getId(), occurrenceKey);
                    }
                }
            }
        }

        return new MaintenanceCheckSummary(evaluated, dueCount, overdueCount, created, skipped);
    }

    private List<Vehicle> resolveVehiclesForPlan(MaintenancePlan plan) {
        if (plan.getVehicleId() != null) {
            return vehicleRepository.findByIdAndOrganizationId(plan.getVehicleId(), plan.getOrganizationId())
                    .filter(v -> v.getStatus() != VehicleStatus.DECOMMISSIONED)
                    .map(List::of)
                    .orElse(List.of());
        }
        if ("GENERAL".equalsIgnoreCase(plan.getCategory()) || "ALL".equalsIgnoreCase(plan.getCategory())) {
            return vehicleRepository.findByOrganizationIdAndStatusNot(plan.getOrganizationId(), VehicleStatus.DECOMMISSIONED);
        }
        return vehicleRepository.findByOrganizationIdAndCategoryIgnoreCaseAndStatusNot(
                plan.getOrganizationId(), plan.getCategory(), VehicleStatus.DECOMMISSIONED
        );
    }

    private void validateIntervals(BigDecimal intervalKm, Integer intervalMonths) {
        if (intervalKm == null && intervalMonths == null) {
            throw new BadRequestException("At least one interval (intervalKm or intervalMonths) must be specified");
        }
    }

    private MaintenancePlanResponse toPlanResponse(MaintenancePlan p) {
        return new MaintenancePlanResponse(
                p.getId(), p.getName(), p.getDescription(), p.getCategory(), p.getVehicleId(),
                p.getIntervalKm(), p.getIntervalMonths(), p.getPriority(), p.isActive(), p.getCreatedAt()
        );
    }
}
