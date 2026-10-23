package org.backend.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.UnauthorizedException;
import org.backend.user.entity.User;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

@Service
public class JwtService {

    private static final String TOKEN_TYPE_CLAIM = "token_type";
    private static final String ACCESS_TOKEN_TYPE = "access";
    private static final String REFRESH_TOKEN_TYPE = "refresh";

    private final JwtProperties jwtProperties;

    public JwtService(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(jwtProperties.getAccessTokenExpirationMs());

        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claims(Map.of(
                        TOKEN_TYPE_CLAIM, ACCESS_TOKEN_TYPE,
                        "email", user.getEmail(),
                        "role", user.getRole().name()))
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(getSigningKey())
                .compact();
    }

    public String generateRefreshToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(jwtProperties.getRefreshTokenExpirationMs());

        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claims(Map.of(TOKEN_TYPE_CLAIM, REFRESH_TOKEN_TYPE))
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(getSigningKey())
                .compact();
    }

    public Long getUserId(String token) {
        return getUserId(token, ACCESS_TOKEN_TYPE);
    }

    public Long getRefreshTokenUserId(String token) {
        return getUserId(token, REFRESH_TOKEN_TYPE);
    }

    private Long getUserId(String token, String expectedTokenType) {
        Claims claims = parseClaims(token);
        if (!expectedTokenType.equals(claims.get(TOKEN_TYPE_CLAIM))) {
            throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_TOKEN);
        }
        try {
            return Long.valueOf(claims.getSubject());
        } catch (NumberFormatException exception) {
            throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_TOKEN);
        }
    }

    public Instant getRefreshTokenExpiresAt() {
        return Instant.now().plusMillis(jwtProperties.getRefreshTokenExpirationMs());
    }

    private Claims parseClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception exception) {
            throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_TOKEN);
        }
    }

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));
    }
}

