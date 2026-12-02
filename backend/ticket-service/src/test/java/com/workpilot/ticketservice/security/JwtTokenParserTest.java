package com.workpilot.ticketservice.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtTokenParserTest {

    private static final String SECRET =
            "d29ya3BpbG90LXVuaXQtdGVzdC1zZWNyZXQta2V5LTAwMDEtcGFkZGVk";
    private static final String OTHER_SECRET =
            "YW5vdGhlci1jb21wbGV0ZWx5LWRpZmZlcmVudC1rZXktMDAwMi1wYWRkZWQ=";

    private JwtTokenParser parser;
    private SecretKey signingKey;
    private UUID userId;

    @BeforeEach
    void setUp() {
        parser = new JwtTokenParser(SECRET);
        signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET));
        userId = UUID.randomUUID();
    }

    @Test
    void validTokenWithWorkspace_returnsAuthenticatedUser() {
        UUID workspaceId = UUID.randomUUID();
        String token = buildToken(signingKey)
                .claim("workspaceId", workspaceId.toString())
                .claim("role", Roles.AGENT)
                .compact();

        assertThat(parser.parse(token))
                .contains(new AuthenticatedUser(
                        userId,
                        "test@example.com",
                        workspaceId,
                        Roles.AGENT
                ));
    }

    @Test
    void validTokenWithoutWorkspace_returnsUserWithNullWorkspaceClaims() {
        String token = buildToken(signingKey).compact();

        assertThat(parser.parse(token))
                .contains(new AuthenticatedUser(
                        userId,
                        "test@example.com",
                        null,
                        null
                ));
    }

    @Test
    void expiredToken_isRejected() {
        String token = Jwts.builder()
                .subject(userId.toString())
                .expiration(new Date(System.currentTimeMillis() - 1_000L))
                .signWith(signingKey)
                .compact();

        assertThat(parser.parse(token)).isEmpty();
    }

    @Test
    void tokenWithoutExpiration_isRejected() {
        String token = Jwts.builder()
                .subject(userId.toString())
                .claim("email", "test@example.com")
                .signWith(signingKey)
                .compact();

        assertThat(parser.parse(token)).isEmpty();
    }

    @Test
    void tokenSignedWithDifferentKey_isRejected() {
        SecretKey otherKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(OTHER_SECRET));
        String token = buildToken(otherKey).compact();

        assertThat(parser.parse(token)).isEmpty();
    }

    @Test
    void randomGarbage_isRejected() {
        assertThat(parser.parse("not-a-jwt")).isEmpty();
    }

    @Test
    void nonUuidSubject_isRejected() {
        String token = Jwts.builder()
                .subject("not-a-uuid")
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(signingKey)
                .compact();

        assertThat(parser.parse(token)).isEmpty();
    }

    @Test
    void nonUuidWorkspaceId_isRejected() {
        String token = buildToken(signingKey)
                .claim("workspaceId", "not-a-uuid")
                .claim("role", Roles.AGENT)
                .compact();

        assertThat(parser.parse(token)).isEmpty();
    }

    private io.jsonwebtoken.JwtBuilder buildToken(SecretKey key) {
        return Jwts.builder()
                .subject(userId.toString())
                .claim("email", "test@example.com")
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(key);
    }
}
