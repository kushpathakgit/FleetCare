package com.fleetcare.maintenance.dto;

import com.fleetcare.maintenance.MaintenanceDueStatus;
import com.fleetcare.workorder.WorkOrderPriority;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public class MaintenanceDtos {

    public record CreateMaintenancePlanRequest(
            @NotBlank @Size(min = 2, max = 150) String name,
            @Size(max = 1000) String description,
            @Size(max = 60) String category,
            UUID vehicleId,
            @DecimalMin("1.0") BigDecimal intervalKm,
            @Min(1) Integer intervalMonths,
            WorkOrderPriority priority
    ) {
    }

    public record UpdateMaintenancePlanRequest(
            @NotBlank @Size(min = 2, max = 150) String name,
            @Size(max = 1000) String description,
            @Size(max = 60) String category,
            @DecimalMin("1.0") BigDecimal intervalKm,
            @Min(1) Integer intervalMonths,
            WorkOrderPriority priority,
            boolean active
    ) {
    }

    public record MaintenancePlanResponse(
            UUID id,
            String name,
            String description,
            String category,
            UUID vehicleId,
            BigDecimal intervalKm,
            Integer intervalMonths,
            WorkOrderPriority priority,
            boolean active,
            Instant createdAt
    ) {
    }

    public record MaintenanceStateResponse(
            UUID id,
            UUID vehicleId,
            String vehicleRegistration,
            String vehicleLabel,
            BigDecimal currentOdometerKm,
            UUID maintenancePlanId,
            String planName,
            WorkOrderPriority priority,
            LocalDate lastCompletedDate,
            BigDecimal lastCompletedKm,
            LocalDate nextDueDate,
            BigDecimal nextDueKm,
            MaintenanceDueStatus status,
            Instant lastEvaluatedAt
    ) {
    }

    public record MaintenanceCheckSummary(
            int evaluatedPairs,
            int dueCount,
            int overdueCount,
            int workOrdersCreated,
            int duplicateWorkOrdersSkipped
    ) {
    }
}
