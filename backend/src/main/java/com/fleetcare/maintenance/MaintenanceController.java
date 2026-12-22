package com.fleetcare.maintenance;

import com.fleetcare.maintenance.dto.MaintenanceDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/maintenance")
public class MaintenanceController {

    private final MaintenanceEngineService maintenanceEngineService;

    public MaintenanceController(MaintenanceEngineService maintenanceEngineService) {
        this.maintenanceEngineService = maintenanceEngineService;
    }

    @GetMapping("/plans")
    public ResponseEntity<List<MaintenancePlanResponse>> listPlans() {
        return ResponseEntity.ok(maintenanceEngineService.listPlans());
    }

    @PostMapping("/plans")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<MaintenancePlanResponse> createPlan(@Valid @RequestBody CreateMaintenancePlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(maintenanceEngineService.createPlan(request));
    }

    @PutMapping("/plans/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<MaintenancePlanResponse> updatePlan(@PathVariable UUID id,
                                                              @Valid @RequestBody UpdateMaintenancePlanRequest request) {
        return ResponseEntity.ok(maintenanceEngineService.updatePlan(id, request));
    }

    @GetMapping("/schedules")
    public ResponseEntity<List<MaintenanceStateResponse>> listSchedules(
            @RequestParam(required = false) MaintenanceDueStatus status) {
        return ResponseEntity.ok(maintenanceEngineService.listSchedules(status));
    }

    @PostMapping("/check")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<MaintenanceCheckSummary> triggerCheck() {
        return ResponseEntity.ok(maintenanceEngineService.runCheckForCurrentOrg());
    }
}
