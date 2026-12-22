package com.fleetcare.common.security;

import com.fleetcare.organization.OrgMembership;
import com.fleetcare.organization.OrgMembershipRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final OrgMembershipRepository membershipRepository;

    public JwtAuthenticationFilter(JwtService jwtService, OrgMembershipRepository membershipRepository) {
        this.jwtService = jwtService;
        this.membershipRepository = membershipRepository;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String traceId = Optional.ofNullable(request.getHeader("X-Trace-Id"))
                .filter(s -> !s.isBlank())
                .orElseGet(() -> UUID.randomUUID().toString().substring(0, 8));
        MDC.put("traceId", traceId);

        try {
            String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7).trim();
                Claims claims = jwtService.parseAndValidate(token);

                UUID userId = UUID.fromString(claims.getSubject());
                UUID orgId = UUID.fromString(claims.get("orgId", String.class));
                String email = claims.get("email", String.class);
                String name = claims.get("name", String.class);

                // Verify live organization membership & derive authoritative role from DB
                Optional<OrgMembership> membershipOpt =
                        membershipRepository.findByOrganizationIdAndUserIdAndActiveTrue(orgId, userId);
                if (membershipOpt.isPresent()) {
                    Role role = membershipOpt.get().getRole();
                    AuthenticatedUser principal = new AuthenticatedUser(userId, email, name, orgId, role);

                    UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                            principal, null, principal.getAuthorities()
                    );
                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(auth);

                    MDC.put("orgId", orgId.toString());
                    MDC.put("userId", userId.toString());
                }
            }
        } catch (JwtException | IllegalArgumentException ex) {
            SecurityContextHolder.clearContext();
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove("traceId");
            MDC.remove("orgId");
            MDC.remove("userId");
        }
    }
}
