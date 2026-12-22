package com.fleetcare.common.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

/**
 * Single source of truth for the active tenant (organization) and user.
 * Always derives tenant identity from Spring SecurityContext — never from client-supplied IDs.
 */
public final class TenantContext {

    private TenantContext() {
    }

    public static AuthenticatedUser currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedUser user)) {
            throw new AccessDeniedException("No authenticated tenant context available");
        }
        return user;
    }

    public static UUID currentOrgId() {
        return currentUser().organizationId();
    }

    public static UUID currentUserId() {
        return currentUser().userId();
    }

    public static Role currentRole() {
        return currentUser().role();
    }
}
