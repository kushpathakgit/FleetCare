package com.fleetcare.fleet;

import com.fleetcare.common.audit.AuditService;
import com.fleetcare.common.exception.BadRequestException;
import com.fleetcare.common.exception.ConflictException;
import com.fleetcare.common.exception.ResourceNotFoundException;
import com.fleetcare.common.security.TenantContext;
import com.fleetcare.common.util.PageResponse;
import com.fleetcare.fleet.dto.FleetDtos.*;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class VehicleService {

    private final VehicleRepository vehicleRepository;
    private final OdometerReadingRepository odometerReadingRepository;
    private final AuditService auditService;

    public VehicleService(VehicleRepository vehicleRepository,
                          OdometerReadingRepository odometerReadingRepository,
                          AuditService auditService) {
        this.vehicleRepository = vehicleRepository;
        this.odometerReadingRepository = odometerReadingRepository;
        this.auditService = auditService;
    }

    @Transactional
    public VehicleResponse create(CreateVehicleRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        String vin = request.vin().trim().toUpperCase();
        String regNo = request.registrationNumber().trim().toUpperCase();

        if (vehicleRepository.existsByOrganizationIdAndVinIgnoreCase(orgId, vin)) {
            throw new ConflictException("A vehicle with VIN '" + vin + "' already exists in your organization");
        }
        if (vehicleRepository.existsByOrganizationIdAndRegistrationNumberIgnoreCase(orgId, regNo)) {
            throw new ConflictException("A vehicle with registration number '" + regNo + "' already exists in your organization");
        }

        Vehicle vehicle = vehicleRepository.save(new Vehicle(
                orgId, vin, regNo, request.make(), request.model(),
                request.category(), request.manufacturingYear(), request.fuelType(),
                request.currentOdometerKm()
        ));

        if (request.currentOdometerKm() != null && request.currentOdometerKm().compareTo(BigDecimal.ZERO) > 0) {
            odometerReadingRepository.save(new OdometerReading(
                    orgId, vehicle.getId(), request.currentOdometerKm(), Instant.now(),
                    TenantContext.currentUserId(), "INITIAL", "Initial odometer reading on registration"
            ));
        }

        auditService.record(orgId, TenantContext.currentUserId(), "VEHICLE_CREATED", "VEHICLE", vehicle.getId(),
                Map.of("vin", vin, "registrationNumber", regNo));

        return toResponse(vehicle);
    }

    @Transactional(readOnly = true)
    public VehicleResponse getById(UUID vehicleId) {
        UUID orgId = TenantContext.currentOrgId();
        Vehicle vehicle = vehicleRepository.findByIdAndOrganizationId(vehicleId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        return toResponse(vehicle);
    }

    @Transactional(readOnly = true)
    public PageResponse<VehicleResponse> search(String query, VehicleStatus status, String category,
                                                FuelType fuelType, Pageable pageable) {
        UUID orgId = TenantContext.currentOrgId();
        Specification<Vehicle> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("organizationId"), orgId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (fuelType != null) {
                predicates.add(cb.equal(root.get("fuelType"), fuelType));
            }
            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("category")), category.trim().toUpperCase()));
            }
            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("vin")), pattern),
                        cb.like(cb.lower(root.get("registrationNumber")), pattern),
                        cb.like(cb.lower(root.get("make")), pattern),
                        cb.like(cb.lower(root.get("model")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Vehicle> page = vehicleRepository.findAll(spec, pageable);
        return PageResponse.from(page, this::toResponse);
    }

    @Transactional
    public VehicleResponse update(UUID vehicleId, UpdateVehicleRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        Vehicle vehicle = vehicleRepository.findByIdAndOrganizationId(vehicleId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));

        if (request.version() != null && !request.version().equals(vehicle.getVersion())) {
            throw new ConflictException("Vehicle was modified concurrently. Please refresh and retry.");
        }

        String newReg = request.registrationNumber().trim().toUpperCase();
        if (!newReg.equalsIgnoreCase(vehicle.getRegistrationNumber())
                && vehicleRepository.existsByOrganizationIdAndRegistrationNumberIgnoreCase(orgId, newReg)) {
            throw new ConflictException("Registration number '" + newReg + "' is already used by another vehicle");
        }

        vehicle.setRegistrationNumber(newReg);
        vehicle.setMake(request.make());
        vehicle.setModel(request.model());
        vehicle.setCategory(request.category());
        vehicle.setManufacturingYear(request.manufacturingYear());
        vehicle.setFuelType(request.fuelType());
        vehicle.setStatus(request.status());
        Vehicle saved = vehicleRepository.save(vehicle);

        auditService.record(orgId, TenantContext.currentUserId(), "VEHICLE_UPDATED", "VEHICLE", saved.getId(),
                Map.of("status", saved.getStatus().name()));
        return toResponse(saved);
    }

    @Transactional
    public void deactivate(UUID vehicleId) {
        UUID orgId = TenantContext.currentOrgId();
        Vehicle vehicle = vehicleRepository.findByIdAndOrganizationId(vehicleId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        vehicle.setStatus(VehicleStatus.DECOMMISSIONED);
        vehicleRepository.save(vehicle);

        auditService.record(orgId, TenantContext.currentUserId(), "VEHICLE_DECOMMISSIONED", "VEHICLE", vehicle.getId(),
                Map.of("vin", vehicle.getVin()));
    }

    /**
     * Records a new odometer reading under a PESSIMISTIC_WRITE row lock on the vehicle.
     * Guarantees monotonic progression even under concurrent updates.
     */
    @Transactional
    public OdometerReadingResponse recordOdometer(UUID vehicleId, RecordOdometerRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        Vehicle vehicle = vehicleRepository.findByIdAndOrganizationIdForUpdate(vehicleId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));

        if (request.readingKm().compareTo(vehicle.getCurrentOdometerKm()) < 0) {
            throw new BadRequestException("Odometer reading (" + request.readingKm()
                    + " km) cannot be less than current reading (" + vehicle.getCurrentOdometerKm() + " km)");
        }

        vehicle.setCurrentOdometerKm(request.readingKm());
        vehicleRepository.save(vehicle);

        OdometerReading reading = odometerReadingRepository.save(new OdometerReading(
                orgId,
                vehicle.getId(),
                request.readingKm(),
                request.recordedAt(),
                TenantContext.currentUserId(),
                request.source(),
                request.notes()
        ));

        return toOdometerResponse(reading);
    }

    @Transactional(readOnly = true)
    public PageResponse<OdometerReadingResponse> getOdometerHistory(UUID vehicleId, Pageable pageable) {
        UUID orgId = TenantContext.currentOrgId();
        if (vehicleRepository.findByIdAndOrganizationId(vehicleId, orgId).isEmpty()) {
            throw new ResourceNotFoundException("Vehicle not found");
        }
        return PageResponse.from(
                odometerReadingRepository.findByOrganizationIdAndVehicleIdOrderByRecordedAtDesc(orgId, vehicleId, pageable),
                this::toOdometerResponse
        );
    }

    public VehicleResponse toResponse(Vehicle v) {
        return new VehicleResponse(
                v.getId(), v.getOrganizationId(), v.getVin(), v.getRegistrationNumber(),
                v.getMake(), v.getModel(), v.getCategory(), v.getManufacturingYear(),
                v.getFuelType(), v.getCurrentOdometerKm(), v.getStatus(),
                v.getLastServiceDate(), v.getLastServiceKm(), v.getVersion(),
                v.getCreatedAt(), v.getUpdatedAt()
        );
    }

    private OdometerReadingResponse toOdometerResponse(OdometerReading r) {
        return new OdometerReadingResponse(
                r.getId(), r.getVehicleId(), r.getReadingKm(), r.getRecordedAt(),
                r.getRecordedByUserId(), r.getSource(), r.getNotes(), r.getCreatedAt()
        );
    }
}
