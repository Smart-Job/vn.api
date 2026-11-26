package org.backend.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.security.JwtService;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ChatSocketAuthentication {
    private static final int MAX_TOKEN_LENGTH = 12_000;

    private final JwtService jwt;
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public ChatSocketAuthentication(
            JwtService jwt,
            NamedParameterJdbcTemplate jdbc,
            ObjectMapper mapper) {
        this.jwt = jwt;
        this.jdbc = jdbc;
        this.mapper = mapper;
    }
    public record Access(long userId, Instant expiresAt) {
    }

    public Access authenticate(String token) {
        if (token == null || token.length() > MAX_TOKEN_LENGTH) {
            throw new UnauthorizedException();
        }
        // The shared JWT service verifies the signature, expiry and access token type.
        long userId = jwt.getUserId(token);
        if (!available(userId)) {
            throw new UnauthorizedException();
        }

        try {
            String encodedPayload = token.split("\\.")[1];
            byte[] payload = Base64.getUrlDecoder().decode(encodedPayload);
            JsonNode claims = mapper.readTree(payload);
            Instant expiresAt = Instant.ofEpochSecond(claims.path("exp").asLong(0));
            if (!expiresAt.isAfter(Instant.now())) {
                throw new UnauthorizedException();
            }
            return new Access(userId, expiresAt);
        } catch (Exception exception) {
            throw new UnauthorizedException();
        }
    }

    public boolean available(long userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM users WHERE id=:id AND NOT is_deleted AND active
                AND email_verified AND role IN ('EMPLOYER','JOB_SEEKER'))
                """, Map.of("id", userId), Boolean.class));
    }
}
