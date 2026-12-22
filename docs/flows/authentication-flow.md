# Authentication & Authorization Flow

1. `POST /api/v1/auth/register` → `AuthController.register()` → `AuthService.register()`
   - Validates unique email.
   - Generates unique slug & saves `Organization`.
   - Hashes password with `BCryptPasswordEncoder` & saves `User`.
   - Creates `OrgMembership` with role `FLEET_ADMIN`.
   - Issues short-lived signed JWT access token (`15m`) + opaque random refresh token (stored **SHA-256 hashed** in `refresh_tokens`).
2. Protected API call → `JwtAuthenticationFilter.doFilterInternal()`
   - Extracts `Authorization: Bearer <token>`.
   - Validates signature, expiry, and `type == "access"` via `JwtService.parseAndValidate()`.
   - Queries `OrgMembershipRepository.findByOrganizationIdAndUserIdAndActiveTrue()` so deactivated members lose access immediately.
   - Sets `AuthenticatedUser` in `SecurityContextHolder` and populates MDC (`traceId`, `orgId`, `userId`).
3. `POST /api/v1/auth/refresh` → `AuthService.refresh()`
   - Hashes presented token, verifies not revoked & not expired.
   - **Rotates** the token (marks old row `revoked = true`, inserts new token row). Replaying an old refresh token returns `401 Unauthorized`.
4. `POST /api/v1/auth/logout` → revokes presented refresh token (or all active tokens for user).
