package com.coldtrack.platform.auth;

import com.coldtrack.modules.identityaccess.application.TokenIssuer;
import com.coldtrack.modules.identityaccess.domain.UserAccount;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtService implements TokenIssuer {

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(
            @Value("${coldtrack.security.jwt.secret}") String secret,
            @Value("${coldtrack.security.jwt.expiration-ms}") long expirationMs) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    @Override
    public String issue(UserAccount userAccount) {
        Instant issuedAt = Instant.now();
        return Jwts.builder()
                .subject(userAccount.email())
                .claim("userId", userAccount.id().toString())
                .claim("tenantId", userAccount.tenantId().toString())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(issuedAt.plusMillis(expirationMs)))
                .signWith(signingKey)
                .compact();
    }

    public AuthenticatedUser parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return new AuthenticatedUser(
                UUID.fromString(claims.get("userId", String.class)),
                UUID.fromString(claims.get("tenantId", String.class)),
                claims.getSubject());
    }
}
