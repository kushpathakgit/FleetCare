package com.fleetcare.fleet;

import com.fleetcare.common.util.PageResponse;
import com.fleetcare.fleet.dto.FleetDtos.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "createdAt", "updatedAt", "make", "model", "manufacturingYear", "currentOdometerKm", "registrationNumber", "status"
    );

    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<VehicleResponse>> list(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) FuelType fuelType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        String safeSort = ALLOWED_SORT_FIELDS.contains(sortBy) ? sortBy : "createdAt";
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(direction, safeSort));
        return ResponseEntity.ok(vehicleService.search(query, status, category, fuelType, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<VehicleResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(vehicleService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<VehicleResponse> create(@Valid @RequestBody CreateVehicleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(vehicleService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<VehicleResponse> update(@PathVariable UUID id, @Valid @RequestBody UpdateVehicleRequest request) {
        return ResponseEntity.ok(vehicleService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN')")
    public ResponseEntity<Void> deactivate(@PathVariable UUID id) {
        vehicleService.deactivate(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/odometer")
    public ResponseEntity<OdometerReadingResponse> recordOdometer(@PathVariable UUID id,
                                                                  @Valid @RequestBody RecordOdometerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(vehicleService.recordOdometer(id, request));
    }

    @GetMapping("/{id}/odometer")
    public ResponseEntity<PageResponse<OdometerReadingResponse>> odometerHistory(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return ResponseEntity.ok(vehicleService.getOdometerHistory(id, pageable));
    }
}
