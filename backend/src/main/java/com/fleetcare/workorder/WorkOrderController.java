package com.fleetcare.workorder;

import com.fleetcare.common.util.PageResponse;
import com.fleetcare.workorder.dto.WorkOrderDtos.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/work-orders")
public class WorkOrderController {

    private final WorkOrderService workOrderService;

    public WorkOrderController(WorkOrderService workOrderService) {
        this.workOrderService = workOrderService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<WorkOrderResponse>> list(
            @RequestParam(required = false) WorkOrderStatus status,
            @RequestParam(required = false) WorkOrderPriority priority,
            @RequestParam(required = false) UUID vehicleId,
            @RequestParam(required = false) UUID technicianId,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(direction, sortBy));
        return ResponseEntity.ok(workOrderService.search(status, priority, vehicleId, technicianId, query, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<WorkOrderDetailResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(workOrderService.getDetail(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<WorkOrderResponse> create(@Valid @RequestBody CreateWorkOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workOrderService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<WorkOrderResponse> update(@PathVariable UUID id, @Valid @RequestBody UpdateWorkOrderRequest request) {
        return ResponseEntity.ok(workOrderService.update(id, request));
    }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<WorkOrderResponse> assign(@PathVariable UUID id, @Valid @RequestBody AssignTechnicianRequest request) {
        return ResponseEntity.ok(workOrderService.assignTechnician(id, request));
    }

    @PostMapping("/{id}/transition")
    public ResponseEntity<WorkOrderResponse> transition(@PathVariable UUID id, @Valid @RequestBody TransitionStatusRequest request) {
        return ResponseEntity.ok(workOrderService.transitionStatus(id, request));
    }

    @PostMapping("/{id}/parts")
    public ResponseEntity<PartResponse> addPart(@PathVariable UUID id, @Valid @RequestBody AddPartRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workOrderService.addPart(id, request));
    }

    @PostMapping("/{id}/complete")
    public ResponseEntity<WorkOrderResponse> complete(@PathVariable UUID id, @Valid @RequestBody CompleteWorkOrderRequest request) {
        return ResponseEntity.ok(workOrderService.complete(id, request));
    }

    @GetMapping("/maintenance-history")
    public ResponseEntity<PageResponse<MaintenanceRecordResponse>> history(
            @RequestParam(required = false) UUID vehicleId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return ResponseEntity.ok(workOrderService.getMaintenanceHistory(vehicleId, pageable));
    }
}
