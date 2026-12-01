package com.workpilot.authservice.service;

import com.workpilot.authservice.entity.User;
import com.workpilot.authservice.entity.WorkspaceRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    // Base64-encoded keys, long enough for HS256 (at least 32 bytes).
    private static final String SECRET =
            "d29ya3BpbG90LXVuaXQtdGVzdC1zZWNyZXQta2V5LTAwMDEtcGFkZGVk";
    private static final String OTHER_SECRET =
            "YW5vdGhlci1jb21wbGV0ZWx5LWRpZmZlcmVudC1rZXktMDAwMi1wYWRkZWQ=";

    private JwtService jwtService;
    private User user;
    private UUID userId;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(SECRET, 3_600_000L);

        userId = UUID.randomUUID();
        user = new User("Test User", "test@example.com", "hash", true);

        // Ids are normally assigned by the database, so set one by hand.
        ReflectionTestUtils.setField(user, "id", userId);
    }

    @Test
    void tokenWithWorkspace_carriesWorkspaceIdAndRole() {
        UUID workspaceId = UUID.randomUUID();

        String token = jwtService.generateToken(user, workspaceId, WorkspaceRole.AGENT);
        Claims claims = jwtService.extractClaims(token);

        assertThat(claims.getSubject()).isEqualTo(userId.toString());
        assertThat(claims.get("email", String.class)).isEqualTo("test@example.com");
        assertThat(claims.get("workspaceId", String.class)).isEqualTo(workspaceId.toString());
        assertThat(claims.get("role", String.class)).isEqualTo("AGENT");
    }

    @Test
    void tokenWithoutWorkspace_hasNoWorkspaceClaims() {
        String token = jwtService.generateToken(user);
        Claims claims = jwtService.extractClaims(token);

        assertThat(claims.get("workspaceId")).isNull();
        assertThat(claims.get("role")).isNull();
    }

    @Test
    void validToken_isAcceptedAndUserIdCanBeExtracted() {
        String token = jwtService.generateToken(user);

        assertThat(jwtService.isTokenValid(token)).isTrue();
        assertThat(jwtService.extractUserId(token)).isEqualTo(userId);
    }

    @Test
    void tokenSignedWithAnotherKey_isRejected() {
        JwtService otherService = new JwtService(OTHER_SECRET, 3_600_000L);
        String forgedToken = otherService.generateToken(user);

        assertThat(jwtService.isTokenValid(forgedToken)).isFalse();
    }

    @Test
    void expiredToken_isRejected() {
        // A negative lifetime produces a token that is already expired.
        JwtService shortLivedService = new JwtService(SECRET, -1_000L);
        String expiredToken = shortLivedService.generateToken(user);

        assertThat(jwtService.isTokenValid(expiredToken)).isFalse();
    }

    @Test
    void tokenWithoutExpiration_isRejected() {
        String token = Jwts.builder()
                .subject(userId.toString())
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)))
                .compact();

        assertThat(jwtService.isTokenValid(token)).isFalse();
    }
}
