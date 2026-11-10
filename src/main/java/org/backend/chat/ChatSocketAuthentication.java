package org.backend.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.backend.common.exception.UnauthorizedException;
import org.backend.common.security.JwtService;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ChatSocketAuthentication {
    private final JwtService jwt;
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public record Access(long userId,Instant expiresAt) {}

    public Access authenticate(String token) {
        if(token==null || token.length()>12000) throw new UnauthorizedException();
        long id=jwt.getUserId(token); // Existing signature, expiry AND access-token-type verification.
        if(!available(id)) throw new UnauthorizedException();
        try {
            // Only read exp after the existing JwtService has verified this exact token.
            var claims=mapper.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
            var expiry=Instant.ofEpochSecond(claims.path("exp").asLong(0));
            if(!expiry.isAfter(Instant.now())) throw new UnauthorizedException();
            return new Access(id,expiry);
        } catch(Exception e) { throw new UnauthorizedException(); }
    }
    public boolean available(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM users WHERE id=:id AND NOT is_deleted AND active
                AND email_verified AND role IN ('EMPLOYER','JOB_SEEKER'))
                """,Map.of("id",id),Boolean.class));
    }
}
