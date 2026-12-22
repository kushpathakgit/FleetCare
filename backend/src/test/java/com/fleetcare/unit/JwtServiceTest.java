package com.fleetcare.unit;

import com.fleetcare.common.security.JwtService;
import com.fleetcare.common.security.Role;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final String SECRET = "ZmxlZXRjYXJlLXRlc3Qtc2VjcmV0LWtleS1mb3ItdW5pdC10ZXN0cy0yNTZiaXRzLW1pbmltdW0=";

    @Test
    void generatesAndValidatesAccessToken() {
        JwtService jwt = new JwtService(SECRET, 60_000, 600_000);
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();

        String token = jwt.generateAccessToken(userId, "test@fleet.io", "Test User", orgId, Role.FLEET_MANAGER);
        var claims = jwt.parseAndValidate(token);

        assertEquals(userId.toString(), claims.getSubject());
        assertEquals(orgId.toString(), claims.get("orgId", String.class));
        assertEquals("FLEET_MANAGER", claims.get("role", String.class));
    }

    @Test
    void rejectsExpiredJwt() {
        JwtService jwt = new JwtService(SECRET, -1000, 600_000);
        String token = jwt.generateAccessToken(UUID.randomUUID(), "a@b.com", "A", UUID.randomUUID(), Role.TECHNICIAN);
        assertThrows(JwtException.class, () -> jwt.parseAndValidate(token));
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() {
        JwtService issuer = new JwtService(SECRET, 60_000, 600_000);
        JwtService verifier = new JwtService("YW5vdGhlci1kaWZmZXJlbnQtc2VjcmV0LWtleS1mb3ItdGVzdHMtMjU2Yml0cy1taW5pbXVt", 60_000, 600_000);
        String token = issuer.generateAccessToken(UUID.randomUUID(), "a@b.com", "A", UUID.randomUUID(), Role.FLEET_ADMIN);
        assertThrows(JwtException.class, () -> verifier.parseAndValidate(token));
    }
}
