package com.fleetcare.organization;

import com.fleetcare.organization.dto.OrganizationDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organization")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public ResponseEntity<OrganizationResponse> getCurrentOrganization() {
        return ResponseEntity.ok(organizationService.getCurrentOrganization());
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN')")
    public ResponseEntity<OrganizationResponse> updateCurrentOrganization(@Valid @RequestBody UpdateOrganizationRequest request) {
        return ResponseEntity.ok(organizationService.updateCurrentOrganization(request));
    }

    @GetMapping("/members")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<List<MemberResponse>> listMembers() {
        return ResponseEntity.ok(organizationService.listMembers());
    }

    @PostMapping("/members")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN')")
    public ResponseEntity<MemberResponse> addMember(@Valid @RequestBody InviteMemberRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(organizationService.addMember(request));
    }

    @PatchMapping("/members/{membershipId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN')")
    public ResponseEntity<MemberResponse> updateMember(@PathVariable UUID membershipId,
                                                       @Valid @RequestBody UpdateMemberRoleRequest request) {
        return ResponseEntity.ok(organizationService.updateMember(membershipId, request));
    }
}
