package com.fleetcare.technician;

import com.fleetcare.technician.dto.TechnicianDtos.*;
import com.fleetcare.workorder.WorkOrder;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/technicians")
public class TechnicianController {

    private final TechnicianService technicianService;

    public TechnicianController(TechnicianService technicianService) {
        this.technicianService = technicianService;
    }

    @GetMapping
    public ResponseEntity<List<TechnicianResponse>> list() {
        return ResponseEntity.ok(technicianService.list());
    }

    @GetMapping("/{id}")
    public ResponseEntity<TechnicianResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(technicianService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<TechnicianResponse> create(@Valid @RequestBody CreateTechnicianRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(technicianService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<TechnicianResponse> update(@PathVariable UUID id, @Valid @RequestBody UpdateTechnicianRequest request) {
        return ResponseEntity.ok(technicianService.update(id, request));
    }

    @GetMapping("/{id}/assignments")
    public ResponseEntity<List<AssignmentHistoryResponse>> assignments(@PathVariable UUID id) {
        return ResponseEntity.ok(technicianService.getAssignmentHistory(id));
    }

    @GetMapping("/{id}/work-orders")
    public ResponseEntity<List<Map<String, Object>>> assignedWorkOrders(@PathVariable UUID id) {
        List<WorkOrder> orders = technicianService.getAssignedWorkOrders(id);
        return ResponseEntity.ok(orders.stream().map(w -> Map.<String, Object>of(
                "id", w.getId(),
                "workOrderNumber", w.getWorkOrderNumber(),
                "vehicleId", w.getVehicleId(),
                "title", w.getTitle(),
                "status", w.getStatus().name(),
                "priority", w.getPriority().name(),
                "dueDate", w.getDueDate() == null ? "" : w.getDueDate().toString()
        )).toList());
    }
}
