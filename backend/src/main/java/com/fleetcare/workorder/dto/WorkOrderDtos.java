package com.fleetcare.workorder.dto;

import com.fleetcare.workorder.WorkOrderPriority;
import com.fleetcare.workorder.WorkOrderSourceType;
import com.fleetcare.workorder.WorkOrderStatus;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class WorkOrderDtos {

    public record CreateWorkOrderRequest(
            @NotNull UUID vehicleId,
            UUID maintenancePlanId,
            @NotBlank @Size(min = 3, max = 200) String title,
            @Size(max = 2000) String description,
            WorkOrderPriority priority,
            WorkOrderSourceType sourceType,
            String maintenanceOccurrenceKey,
            @DecimalMin("0.0") BigDecimal estimatedCost,
            LocalDate dueDate
    ) {
    }

    public record UpdateWorkOrderRequest(
            @NotBlank @Size(min = 3, max = 200) String title,
            @Size(max = 2000) String description,
            @NotNull WorkOrderPriority priority,
            @Size(max = 4000) String repairNotes,
            @DecimalMin("0.0") BigDecimal estimatedCost,
            LocalDate dueDate,
            Long version
    ) {
    }

    public record TransitionStatusRequest(
            @NotNull WorkOrderStatus targetStatus,
            @Size(max = 2000) String notes,
            Long version
    ) {
    }

    public record AssignTechnicianRequest(
            @NotNull UUID technicianId,
            @Size(max = 500) String notes,
            Long version
    ) {
    }

    public record AddPartRequest(
            @NotBlank @Size(max = 150) String partName,
            @Size(max = 80) String partNumber,
            @Min(1) int quantity,
            @NotNull @DecimalMin("0.0") BigDecimal unitCost,
            @Size(max = 500) String notes
    ) {
    }

    public record CompleteWorkOrderRequest(
            @Size(max = 4000) String repairNotes,
            @DecimalMin("0.0") BigDecimal odometerKm,
            @DecimalMin("0.0") BigDecimal actualCost,
            Long version
    ) {
    }

    public record PartResponse(
            UUID id,
            String partName,
            String partNumber,
            int quantity,
            BigDecimal unitCost,
            BigDecimal lineTotal,
            String notes,
            Instant createdAt
    ) {
    }

    public record WorkOrderResponse(
            UUID id,
            String workOrderNumber,
            UUID vehicleId,
            String vehicleRegistration,
            String vehicleLabel,
            UUID maintenancePlanId,
            UUID assignedTechnicianId,
            String assignedTechnicianName,
            String title,
            String description,
            WorkOrderStatus status,
            Set<WorkOrderStatus> allowedNextStatuses,
            WorkOrderPriority priority,
            WorkOrderSourceType sourceType,
            String repairNotes,
            BigDecimal estimatedCost,
            BigDecimal actualCost,
            LocalDate dueDate,
            Instant startedAt,
            Instant completedAt,
            BigDecimal odometerAtCompletionKm,
            Long version,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record WorkOrderDetailResponse(
            WorkOrderResponse workOrder,
            List<PartResponse> parts
    ) {
    }

    public record MaintenanceRecordResponse(
            UUID id,
            UUID vehicleId,
            UUID workOrderId,
            UUID maintenancePlanId,
            UUID technicianId,
            LocalDate serviceDate,
            BigDecimal odometerKm,
            String summary,
            BigDecimal totalCost,
            Instant createdAt
    ) {
    }
}
