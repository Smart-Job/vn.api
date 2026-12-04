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
    private static final String TOKEN_VERSION_CLAIM = "token_version";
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
                        TOKEN_VERSION_CLAIM, user.getTokenVersion(),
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
                .claims(Map.of(TOKEN_TYPE_CLAIM, REFRESH_TOKEN_TYPE,
                        TOKEN_VERSION_CLAIM, user.getTokenVersion()))
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(getSigningKey())
                .compact();
    }

    public Long getUserId(String token) {
        return getAccessTokenIdentity(token).userId();
    }

    public Long getRefreshTokenUserId(String token) {
        return getRefreshTokenIdentity(token).userId();
    }

    public TokenIdentity getAccessTokenIdentity(String token) {
        return getTokenIdentity(token, ACCESS_TOKEN_TYPE);
    }

    public TokenIdentity getRefreshTokenIdentity(String token) {
        return getTokenIdentity(token, REFRESH_TOKEN_TYPE);
    }

    private TokenIdentity getTokenIdentity(String token, String expectedTokenType) {
        Claims claims = parseClaims(token);
        if (!expectedTokenType.equals(claims.get(TOKEN_TYPE_CLAIM))) {
            throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_TOKEN);
        }
        try {
            Long userId = Long.valueOf(claims.getSubject());
            Object versionClaim = claims.get(TOKEN_VERSION_CLAIM);
            // Tokens issued before this claim was introduced belong to version zero.
            if (versionClaim != null && !(versionClaim instanceof Integer || versionClaim instanceof Long)) {
                throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_TOKEN);
            }
            long version = versionClaim == null ? 0 : ((Number) versionClaim).longValue();
            if (version < 0) {
                throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_TOKEN);
            }
            return new TokenIdentity(userId, version);
        } catch (NumberFormatException exception) {
            throw new UnauthorizedException(ErrorMessage.AUTH_INVALID_TOKEN);
        }
    }

    public record TokenIdentity(Long userId, long version) {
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

