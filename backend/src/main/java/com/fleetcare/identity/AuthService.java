package com.fleetcare.identity;

import com.fleetcare.common.audit.AuditService;
import com.fleetcare.common.exception.BadRequestException;
import com.fleetcare.common.exception.ConflictException;
import com.fleetcare.common.security.JwtService;
import com.fleetcare.common.security.Role;
import com.fleetcare.identity.dto.AuthDtos.*;
import com.fleetcare.organization.OrgMembership;
import com.fleetcare.organization.OrgMembershipRepository;
import com.fleetcare.organization.Organization;
import com.fleetcare.organization.OrganizationRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final OrgMembershipRepository membershipRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(UserRepository userRepository,
                       OrganizationRepository organizationRepository,
                       OrgMembershipRepository membershipRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ConflictException("An account with this email already exists");
        }

        String slug = generateUniqueSlug(request.organizationName());
        Organization org = organizationRepository.save(
                new Organization(request.organizationName().trim(), slug, request.industry())
        );

        User user = userRepository.save(new User(
                request.email(),
                passwordEncoder.encode(request.password()),
                request.fullName(),
                request.phone()
        ));

        OrgMembership membership = membershipRepository.save(
                new OrgMembership(org.getId(), user.getId(), Role.FLEET_ADMIN)
        );

        auditService.record(org.getId(), user.getId(), "USER_REGISTERED", "USER", user.getId(),
                Map.of("email", user.getEmail(), "organization", org.getName(), "role", membership.getRole().name()));

        return issueTokens(user, org, membership.getRole());
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email())
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid credentials");
        }

        List<OrgMembership> memberships = membershipRepository.findByUserIdAndActiveTrue(user.getId());
        if (memberships.isEmpty()) {
            throw new BadCredentialsException("User has no active organization membership");
        }

        OrgMembership membership;
        if (request.organizationId() != null) {
            membership = memberships.stream()
                    .filter(m -> m.getOrganizationId().equals(request.organizationId()))
                    .findFirst()
                    .orElseThrow(() -> new BadCredentialsException("User does not belong to the requested organization"));
        } else {
            membership = memberships.get(0);
        }

        Organization org = organizationRepository.findById(membership.getOrganizationId())
                .filter(Organization::isActive)
                .orElseThrow(() -> new BadCredentialsException("Organization is inactive"));

        auditService.record(org.getId(), user.getId(), "USER_LOGIN", "USER", user.getId(),
                Map.of("email", user.getEmail()));

        return issueTokens(user, org, membership.getRole());
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest request) {
        String tokenHash = sha256(request.refreshToken());
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        if (stored.isRevoked() || stored.isExpired()) {
            throw new BadCredentialsException("Refresh token has expired or been revoked");
        }

        User user = userRepository.findById(stored.getUserId())
                .filter(User::isActive)
                .orElseThrow(() -> new BadCredentialsException("User is inactive"));

        OrgMembership membership = membershipRepository
                .findByOrganizationIdAndUserIdAndActiveTrue(stored.getOrganizationId(), user.getId())
                .orElseThrow(() -> new BadCredentialsException("Organization membership is no longer active"));

        Organization org = organizationRepository.findById(membership.getOrganizationId())
                .filter(Organization::isActive)
                .orElseThrow(() -> new BadCredentialsException("Organization is inactive"));

        // Rotate refresh token so replayed old tokens are rejected
        stored.revoke();
        refreshTokenRepository.save(stored);

        return issueTokens(user, org, membership.getRole());
    }

    @Transactional
    public void logout(LogoutRequest request, UUID currentUserId) {
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            refreshTokenRepository.findByTokenHash(sha256(request.refreshToken()))
                    .ifPresent(token -> {
                        if (currentUserId == null || token.getUserId().equals(currentUserId)) {
                            token.revoke();
                            refreshTokenRepository.save(token);
                        }
                    });
        } else if (currentUserId != null) {
            refreshTokenRepository.revokeAllForUser(currentUserId, Instant.now());
        }
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId, UUID orgId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadRequestException("User not found"));
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new BadRequestException("Organization not found"));
        OrgMembership membership = membershipRepository.findByOrganizationIdAndUserIdAndActiveTrue(orgId, userId)
                .orElseThrow(() -> new BadCredentialsException("Membership inactive"));
        return new UserProfileResponse(
                user.getId(), user.getEmail(), user.getFullName(), user.getPhone(),
                org.getId(), org.getName(), membership.getRole()
        );
    }

    private AuthResponse issueTokens(User user, Organization org, Role role) {
        String accessToken = jwtService.generateAccessToken(
                user.getId(), user.getEmail(), user.getFullName(), org.getId(), role
        );

        byte[] randomBytes = new byte[48];
        secureRandom.nextBytes(randomBytes);
        String rawRefreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        refreshTokenRepository.save(new RefreshToken(
                user.getId(),
                org.getId(),
                sha256(rawRefreshToken),
                Instant.now().plusMillis(jwtService.getRefreshExpirationMs())
        ));

        UserProfileResponse profile = new UserProfileResponse(
                user.getId(), user.getEmail(), user.getFullName(), user.getPhone(),
                org.getId(), org.getName(), role
        );

        return new AuthResponse(accessToken, rawRefreshToken, "Bearer", jwtService.getAccessExpirationSeconds(), profile);
    }

    private String generateUniqueSlug(String orgName) {
        String base = orgName.toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (base.isBlank()) {
            base = "fleet-org";
        }
        String candidate = base;
        int suffix = 1;
        while (organizationRepository.existsBySlug(candidate)) {
            candidate = base + "-" + suffix++;
        }
        return candidate;
    }

    public static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }
}
