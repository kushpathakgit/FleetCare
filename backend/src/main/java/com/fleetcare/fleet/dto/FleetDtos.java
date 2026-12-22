package com.fleetcare.fleet.dto;

import com.fleetcare.fleet.FuelType;
import com.fleetcare.fleet.VehicleStatus;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public class FleetDtos {

    public record CreateVehicleRequest(
            @NotBlank @Size(min = 5, max = 32) String vin,
            @NotBlank @Size(min = 2, max = 32) String registrationNumber,
            @NotBlank @Size(max = 80) String make,
            @NotBlank @Size(max = 80) String model,
            @Size(max = 60) String category,
            @Min(1980) @Max(2100) int manufacturingYear,
            @NotNull FuelType fuelType,
            @NotNull @DecimalMin("0.0") BigDecimal currentOdometerKm
    ) {
    }

    public record UpdateVehicleRequest(
            @NotBlank @Size(min = 2, max = 32) String registrationNumber,
            @NotBlank @Size(max = 80) String make,
            @NotBlank @Size(max = 80) String model,
            @Size(max = 60) String category,
            @Min(1980) @Max(2100) int manufacturingYear,
            @NotNull FuelType fuelType,
            @NotNull VehicleStatus status,
            Long version
    ) {
    }

    public record RecordOdometerRequest(
            @NotNull @DecimalMin("0.0") BigDecimal readingKm,
            Instant recordedAt,
            @Size(max = 40) String source,
            @Size(max = 500) String notes
    ) {
    }

    public record VehicleResponse(
            UUID id,
            UUID organizationId,
            String vin,
            String registrationNumber,
            String make,
            String model,
            String category,
            int manufacturingYear,
            FuelType fuelType,
            BigDecimal currentOdometerKm,
            VehicleStatus status,
            LocalDate lastServiceDate,
            BigDecimal lastServiceKm,
            Long version,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record OdometerReadingResponse(
            UUID id,
            UUID vehicleId,
            BigDecimal readingKm,
            Instant recordedAt,
            UUID recordedByUserId,
            String source,
            String notes,
            Instant createdAt
    ) {
    }
}
