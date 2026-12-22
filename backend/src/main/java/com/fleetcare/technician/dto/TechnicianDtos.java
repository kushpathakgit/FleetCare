package com.fleetcare.technician.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public class TechnicianDtos {

    public record CreateTechnicianRequest(
            @NotBlank @Size(max = 40) String employeeCode,
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank @Email @Size(max = 255) String email,
            @Size(max = 30) String phone,
            @Size(max = 100) String specialization,
            UUID userId
    ) {
    }

    public record UpdateTechnicianRequest(
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank @Email @Size(max = 255) String email,
            @Size(max = 30) String phone,
            @Size(max = 100) String specialization,
            boolean active,
            UUID userId
    ) {
    }

    public record TechnicianResponse(
            UUID id,
            UUID userId,
            String employeeCode,
            String fullName,
            String email,
            String phone,
            String specialization,
            boolean active,
            long activeWorkOrderCount,
            Instant createdAt
    ) {
    }

    public record AssignmentHistoryResponse(
            UUID id,
            UUID workOrderId,
            UUID technicianId,
            String technicianName,
            UUID assignedByUserId,
            Instant assignedAt,
            Instant unassignedAt,
            String notes
    ) {
    }
}
