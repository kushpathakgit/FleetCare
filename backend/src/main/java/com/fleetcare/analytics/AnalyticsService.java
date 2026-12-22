package com.fleetcare.analytics;

import com.fleetcare.common.security.TenantContext;
import com.fleetcare.fleet.VehicleRepository;
import com.fleetcare.fleet.VehicleStatus;
import com.fleetcare.maintenance.MaintenanceDueStatus;
import com.fleetcare.maintenance.VehicleMaintenanceStateRepository;
import com.fleetcare.technician.Technician;
import com.fleetcare.technician.TechnicianRepository;
import com.fleetcare.workorder.MaintenanceRecordRepository;
import com.fleetcare.workorder.WorkOrderRepository;
import com.fleetcare.workorder.WorkOrderStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class AnalyticsService {

    private static final List<WorkOrderStatus> OPEN_STATUSES = List.of(
            WorkOrderStatus.CREATED, WorkOrderStatus.TRIAGED, WorkOrderStatus.ASSIGNED,
            WorkOrderStatus.IN_PROGRESS, WorkOrderStatus.WAITING_FOR_PARTS
    );
    private static final List<WorkOrderStatus> ACTIVE_ASSIGNED_STATUSES = List.of(
            WorkOrderStatus.ASSIGNED, WorkOrderStatus.IN_PROGRESS, WorkOrderStatus.WAITING_FOR_PARTS
    );

    private final VehicleRepository vehicleRepository;
    private final VehicleMaintenanceStateRepository maintenanceStateRepository;
    private final WorkOrderRepository workOrderRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final TechnicianRepository technicianRepository;
    private final DashboardCacheService cacheService;

    public AnalyticsService(VehicleRepository vehicleRepository,
                            VehicleMaintenanceStateRepository maintenanceStateRepository,
                            WorkOrderRepository workOrderRepository,
                            MaintenanceRecordRepository maintenanceRecordRepository,
                            TechnicianRepository technicianRepository,
                            DashboardCacheService cacheService) {
        this.vehicleRepository = vehicleRepository;
        this.maintenanceStateRepository = maintenanceStateRepository;
        this.workOrderRepository = workOrderRepository;
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.technicianRepository = technicianRepository;
        this.cacheService = cacheService;
    }

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard() {
        UUID orgId = TenantContext.currentOrgId();
        return cacheService.get(orgId, DashboardResponse.class)
                .map(cached -> new DashboardResponse(
                        cached.totalVehicles(), cached.activeVehicles(),
                        cached.vehiclesInMaintenance(), cached.vehiclesRequiringMaintenance(),
                        cached.overdueMaintenanceCount(), cached.openWorkOrders(),
                        cached.completedWorkOrders(), cached.technicianWorkload(),
                        cached.monthlyActivity(), true, cached.generatedAt()
                ))
                .orElseGet(() -> {
                    DashboardResponse fresh = computeDashboard(orgId);
                    cacheService.put(orgId, fresh);
                    return fresh;
                });
    }

    private DashboardResponse computeDashboard(UUID orgId) {
        long totalVehicles = vehicleRepository.countByOrganizationId(orgId);
        long activeVehicles = vehicleRepository.countByOrganizationIdAndStatus(orgId, VehicleStatus.ACTIVE);
        long inMaintenance = vehicleRepository.countByOrganizationIdAndStatus(orgId, VehicleStatus.IN_MAINTENANCE);
        long requiringMaintenance = maintenanceStateRepository.countDistinctVehiclesByStatusIn(
                orgId, List.of(MaintenanceDueStatus.DUE, MaintenanceDueStatus.OVERDUE)
        );
        long overdueCount = maintenanceStateRepository.countByOrganizationIdAndStatus(
                orgId, MaintenanceDueStatus.OVERDUE
        );
        long openWorkOrders = workOrderRepository.countByOrganizationIdAndStatusIn(orgId, OPEN_STATUSES);
        long completedWorkOrders = workOrderRepository.countByOrganizationIdAndStatus(orgId, WorkOrderStatus.COMPLETED);

        Map<UUID, Long> workloadMap = new HashMap<>();
        for (Object[] row : workOrderRepository.countActiveWorkOrdersByTechnician(orgId, ACTIVE_ASSIGNED_STATUSES)) {
            workloadMap.put((UUID) row[0], (Long) row[1]);
        }
        List<TechnicianWorkloadItem> workload = technicianRepository
                .findByOrganizationIdAndActiveTrueOrderByFullNameAsc(orgId).stream()
                .map(t -> new TechnicianWorkloadItem(t.getId(), t.getFullName(), t.getSpecialization(),
                        workloadMap.getOrDefault(t.getId(), 0L)))
                .toList();

        LocalDate sixMonthsAgo = LocalDate.now().minusMonths(6).withDayOfMonth(1);
        List<MonthlyActivityItem> monthly = maintenanceRecordRepository.getMonthlyActivity(orgId, sixMonthsAgo).stream()
                .map(row -> new MonthlyActivityItem(
                        String.valueOf(row[0]),
                        ((Number) row[1]).longValue(),
                        row[2] == null ? BigDecimal.ZERO : new BigDecimal(row[2].toString())
                ))
                .toList();

        return new DashboardResponse(
                totalVehicles, activeVehicles, inMaintenance, requiringMaintenance,
                overdueCount, openWorkOrders, completedWorkOrders, workload, monthly,
                false, Instant.now()
        );
    }

    public record TechnicianWorkloadItem(UUID technicianId, String name, String specialization, long activeWorkOrders) {
    }

    public record MonthlyActivityItem(String month, long completedServices, BigDecimal totalCost) {
    }

    public record DashboardResponse(
            long totalVehicles,
            long activeVehicles,
            long vehiclesInMaintenance,
            long vehiclesRequiringMaintenance,
            long overdueMaintenanceCount,
            long openWorkOrders,
            long completedWorkOrders,
            List<TechnicianWorkloadItem> technicianWorkload,
            List<MonthlyActivityItem> monthlyActivity,
            boolean cacheHit,
            Instant generatedAt
    ) {
    }
}

@RestController
@RequestMapping("/api/v1/analytics")
class AnalyticsController {

    private final AnalyticsService analyticsService;

    AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<AnalyticsService.DashboardResponse> dashboard() {
        return ResponseEntity.ok(analyticsService.getDashboard());
    }
}
