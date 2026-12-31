package com.nearconnect.security;

import com.nearconnect.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private static final String CLAIM_TOKEN_TYPE = "typ";
    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_REFRESH = "refresh";

    private final SecretKey signingKey;
    private final long accessTokenMinutes;
    private final long refreshTokenDays;

    public JwtService(AppProperties properties) {
        byte[] keyBytes = properties.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("nearconnect.jwt.secret must be at least 32 bytes");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.accessTokenMinutes = properties.jwt().accessTokenMinutes();
        this.refreshTokenDays = properties.jwt().refreshTokenDays();
    }

    public String createAccessToken(UUID userId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(accessTokenMinutes, ChronoUnit.MINUTES);
        return buildToken(userId, TYPE_ACCESS, now, expiresAt);
    }

    public String createRefreshToken(UUID userId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(refreshTokenDays, ChronoUnit.DAYS);
        return buildToken(userId, TYPE_REFRESH, now, expiresAt);
    }

    public UUID parseAccessToken(String token) {
        return parseTokenOfType(token, TYPE_ACCESS);
    }

    public UUID parseRefreshToken(String token) {
        return parseTokenOfType(token, TYPE_REFRESH);
    }

    private String buildToken(UUID userId, String type, Instant issuedAt, Instant expiresAt) {
        return Jwts.builder()
                .subject(userId.toString())
                .claim(CLAIM_TOKEN_TYPE, type)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
    }

    private UUID parseTokenOfType(String token, String expectedType) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        String actualType = claims.get(CLAIM_TOKEN_TYPE, String.class);
        if (!expectedType.equals(actualType)) {
            throw new JwtException("Invalid token type");
        }
        return UUID.fromString(claims.getSubject());
    }
}
