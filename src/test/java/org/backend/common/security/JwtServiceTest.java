package org.backend.common.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.UnauthorizedException;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    static final String TEST_SECRET = "jwt-test-only-secret-at-least-32-bytes-long";
    private JwtService service;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);
        properties.setAccessTokenExpirationMs(60_000);
        properties.setRefreshTokenExpirationMs(120_000);
        service = new JwtService(properties);
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void acceptsEachTokenOnlyForItsIntendedPurpose(UserRole role) {
        User user = User.builder().id(7L).email("test@example.com").role(role)
                .tokenVersion(3).build();
        String accessToken = service.generateAccessToken(user);
        String refreshToken = service.generateRefreshToken(user);

        assertEquals(user.getId(), service.getUserId(accessToken));
        assertEquals(user.getId(), service.getRefreshTokenUserId(refreshToken));
        assertEquals(3, service.getAccessTokenIdentity(accessToken).version());
        assertEquals(3, service.getRefreshTokenIdentity(refreshToken).version());
        assertInvalid(() -> service.getUserId(refreshToken));
        assertInvalid(() -> service.getRefreshTokenUserId(accessToken));
    }

    @Test
    void tokensIssuedBeforeVersionClaimBelongToVersionZero() {
        String token = signedToken("7", "access", Instant.now().plusSeconds(60), TEST_SECRET);

        assertEquals(0, service.getAccessTokenIdentity(token).version());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ACCESS", "REFRESH", "unknown"})
    void rejectsUnrecognizedTokenTypes(String type) {
        String token = signedToken("7", type, Instant.now().plusSeconds(60), TEST_SECRET);

        assertInvalid(() -> service.getUserId(token));
        assertInvalid(() -> service.getRefreshTokenUserId(token));
    }

    @Test
    void rejectsTokenWithoutType() {
        String token = signedToken("7", null, Instant.now().plusSeconds(60), TEST_SECRET);

        assertInvalid(() -> service.getUserId(token));
        assertInvalid(() -> service.getRefreshTokenUserId(token));
    }

    @Test
    void rejectsNonStringTokenTypeAsUnauthorized() {
        String token = signedToken("7", 123, Instant.now().plusSeconds(60), TEST_SECRET);

        assertInvalid(() -> service.getUserId(token));
        assertInvalid(() -> service.getRefreshTokenUserId(token));
    }

    @ParameterizedTest
    @ValueSource(strings = {"access", "refresh"})
    void rejectsInvalidSubjectAsUnauthorized(String type) {
        String token = signedToken("not-a-user-id", type, Instant.now().plusSeconds(60), TEST_SECRET);

        assertInvalid(() -> service.getUserId(token));
        assertInvalid(() -> service.getRefreshTokenUserId(token));
    }

    @ParameterizedTest
    @ValueSource(strings = {"access", "refresh"})
    void rejectsExpiredTokens(String type) {
        String token = signedToken("7", type, Instant.now().minusSeconds(60), TEST_SECRET);

        assertInvalid(() -> service.getUserId(token));
        assertInvalid(() -> service.getRefreshTokenUserId(token));
    }

    @ParameterizedTest
    @ValueSource(strings = {"access", "refresh"})
    void rejectsTokensSignedWithAnotherKey(String type) {
        String token = signedToken("7", type, Instant.now().plusSeconds(60),
                "another-test-only-secret-at-least-32-bytes");

        assertInvalid(() -> service.getUserId(token));
        assertInvalid(() -> service.getRefreshTokenUserId(token));
    }

    private String signedToken(String subject, Object type, Instant expiresAt, String secret) {
        return Jwts.builder()
                .subject(subject)
                .claim("token_type", type)
                .expiration(Date.from(expiresAt))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    private void assertInvalid(org.junit.jupiter.api.function.Executable action) {
        UnauthorizedException exception = assertThrows(UnauthorizedException.class, action);
        assertEquals(ErrorMessage.AUTH_INVALID_TOKEN, exception.getErrorMessage());
    }
}
