package com.workpilot.ticketservice.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Optional;
import java.util.UUID;

@Service
public class JwtTokenParser {

    private final SecretKey signingKey;

    public JwtTokenParser(@Value("${jwt.secret}") String secret) {
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
    }

    public Optional<AuthenticatedUser> parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            if (claims.getExpiration() == null) {
                return Optional.empty();
            }

            UUID userId = parseUuid(claims.getSubject());
            UUID workspaceId = claims.get("workspaceId") == null
                    ? null
                    : parseUuid((String) claims.get("workspaceId"));
            String email = (String) claims.get("email");
            String role = (String) claims.get("role");

            return Optional.of(new AuthenticatedUser(userId, email, workspaceId, role));
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    private UUID parseUuid(String value) {
        UUID uuid = UUID.fromString(value);
        if (!uuid.toString().equalsIgnoreCase(value)) {
            throw new IllegalArgumentException("Invalid UUID format");
        }
        return uuid;
    }
}
