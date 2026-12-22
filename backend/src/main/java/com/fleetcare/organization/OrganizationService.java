package com.fleetcare.organization;

import com.fleetcare.common.audit.AuditService;
import com.fleetcare.common.exception.BadRequestException;
import com.fleetcare.common.exception.ConflictException;
import com.fleetcare.common.exception.ResourceNotFoundException;
import com.fleetcare.common.security.Role;
import com.fleetcare.common.security.TenantContext;
import com.fleetcare.identity.User;
import com.fleetcare.identity.UserRepository;
import com.fleetcare.organization.dto.OrganizationDtos.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final OrgMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public OrganizationService(OrganizationRepository organizationRepository,
                               OrgMembershipRepository membershipRepository,
                               UserRepository userRepository,
                               PasswordEncoder passwordEncoder,
                               AuditService auditService) {
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public OrganizationResponse getCurrentOrganization() {
        UUID orgId = TenantContext.currentOrgId();
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        return toResponse(org);
    }

    @Transactional
    public OrganizationResponse updateCurrentOrganization(UpdateOrganizationRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        org.setName(request.name().trim());
        org.setIndustry(request.industry());
        organizationRepository.save(org);

        auditService.record(orgId, TenantContext.currentUserId(), "ORG_UPDATED", "ORGANIZATION", orgId,
                Map.of("name", org.getName()));
        return toResponse(org);
    }

    @Transactional(readOnly = true)
    public List<MemberResponse> listMembers() {
        UUID orgId = TenantContext.currentOrgId();
        return membershipRepository.findByOrganizationId(orgId).stream()
                .map(m -> {
                    User u = userRepository.findById(m.getUserId()).orElse(null);
                    if (u == null) {
                        return null;
                    }
                    return new MemberResponse(m.getId(), u.getId(), u.getEmail(), u.getFullName(),
                            m.getRole(), m.isActive(), m.getCreatedAt());
                })
                .filter(m -> m != null)
                .toList();
    }

    @Transactional
    public MemberResponse addMember(InviteMemberRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        if (request.role() == Role.SUPER_ADMIN && TenantContext.currentRole() != Role.SUPER_ADMIN) {
            throw new BadRequestException("Only SUPER_ADMIN can assign the SUPER_ADMIN role");
        }

        User user = userRepository.findByEmailIgnoreCase(request.email())
                .orElseGet(() -> userRepository.save(new User(
                        request.email(),
                        passwordEncoder.encode(request.temporaryPassword()),
                        request.fullName(),
                        null
                )));

        if (membershipRepository.existsByOrganizationIdAndUserId(orgId, user.getId())) {
            throw new ConflictException("User is already a member of this organization");
        }

        OrgMembership membership = membershipRepository.save(new OrgMembership(orgId, user.getId(), request.role()));

        auditService.record(orgId, TenantContext.currentUserId(), "MEMBER_ADDED", "ORG_MEMBERSHIP", membership.getId(),
                Map.of("email", user.getEmail(), "role", request.role().name()));

        return new MemberResponse(membership.getId(), user.getId(), user.getEmail(), user.getFullName(),
                membership.getRole(), membership.isActive(), membership.getCreatedAt());
    }

    @Transactional
    public MemberResponse updateMember(UUID membershipId, UpdateMemberRoleRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        OrgMembership membership = membershipRepository.findById(membershipId)
                .filter(m -> m.getOrganizationId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Organization member not found"));

        if (request.role() == Role.SUPER_ADMIN && TenantContext.currentRole() != Role.SUPER_ADMIN) {
            throw new BadRequestException("Only SUPER_ADMIN can assign the SUPER_ADMIN role");
        }

        membership.setRole(request.role());
        membership.setActive(request.active());
        membershipRepository.save(membership);

        User user = userRepository.findById(membership.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        auditService.record(orgId, TenantContext.currentUserId(), "MEMBER_UPDATED", "ORG_MEMBERSHIP", membership.getId(),
                Map.of("role", request.role().name(), "active", request.active()));

        return new MemberResponse(membership.getId(), user.getId(), user.getEmail(), user.getFullName(),
                membership.getRole(), membership.isActive(), membership.getCreatedAt());
    }

    private OrganizationResponse toResponse(Organization org) {
        return new OrganizationResponse(org.getId(), org.getName(), org.getSlug(),
                org.getIndustry(), org.isActive(), org.getCreatedAt());
    }
}
