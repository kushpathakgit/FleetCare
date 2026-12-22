package com.fleetcare.organization.dto;

import com.fleetcare.common.security.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public class OrganizationDtos {

    public record OrganizationResponse(
            UUID id,
            String name,
            String slug,
            String industry,
            boolean active,
            Instant createdAt
    ) {
    }

    public record UpdateOrganizationRequest(
            @NotBlank @Size(min = 2, max = 150) String name,
            @Size(max = 100) String industry
    ) {
    }

    public record MemberResponse(
            UUID membershipId,
            UUID userId,
            String email,
            String fullName,
            Role role,
            boolean active,
            Instant joinedAt
    ) {
    }

    public record InviteMemberRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank @Size(min = 8, max = 100) String temporaryPassword,
            @NotNull Role role
    ) {
    }

    public record UpdateMemberRoleRequest(
            @NotNull Role role,
            boolean active
    ) {
    }
}
