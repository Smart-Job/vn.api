package org.backend.support.realtime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.common.security.JwtService;
import org.backend.support.exception.SupportException;
import org.backend.support.model.SupportModels.Account;
import org.backend.support.model.SupportTypes.Mode;
import org.backend.support.repository.SupportRepository;
import org.backend.user.enums.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

/** A stream lease never replaces current JWT/account/permission checks before a frame is sent. */
@Component
@SupportRealtimeEnabled
public class SupportStreamAuthorization {
    private final JwtService jwt;
    private final SupportRepository repository;
    private final ObjectMapper json;

    public SupportStreamAuthorization(JwtService jwt, SupportRepository repository, ObjectMapper json) {
        this.jwt = jwt; this.repository = repository; this.json = json;
    }

    public String bearer(String header) {
        if (header == null || !header.startsWith("Bearer ") || header.length() > 8_192 || header.substring(7).isBlank()) {
            throw unauthorized();
        }
        return header.substring(7).strip();
    }

    public Instant expiresAt(String verifiedAccessToken, long expectedActor, Mode mode) {
        try {
            if (!current(verifiedAccessToken, expectedActor, mode)) throw unauthorized();
            // JwtService has already verified the exact token's signature, access type and subject.
            // Reading exp here only caps the lifetime; it never supplies identity or grants permission.
            String[] parts = verifiedAccessToken.split("\\.");
            if (parts.length != 3) throw unauthorized();
            JsonNode claims = json.readTree(Base64.getUrlDecoder().decode(parts[1]));
            JsonNode exp = claims.get("exp");
            if (exp == null || !exp.isIntegralNumber() || !exp.canConvertToLong()) throw unauthorized();
            Instant expiration = Instant.ofEpochSecond(exp.longValue());
            if (!expiration.isAfter(Instant.now())) throw unauthorized();
            return expiration;
        } catch (SupportException error) {
            throw error;
        } catch (Exception invalid) {
            throw unauthorized();
        }
    }

    public boolean current(String token, long expectedActor, Mode mode) {
        try {
            if (token == null || jwt.getUserId(token) != expectedActor) return false;
            Account actor = repository.account(expectedActor);
            return actor != null && (mode == Mode.REQUESTER ? actor.requester()
                    : actor.available() && actor.role() == UserRole.ADMIN && actor.has("support_read"));
        } catch (RuntimeException invalidOrUnavailable) {
            return false; // Revocation, expiry and repository outage fail closed for the stream.
        }
    }

    private static SupportException unauthorized() {
        return new SupportException(HttpStatus.UNAUTHORIZED, "SUPPORT_STREAM_AUTH_REQUIRED",
                "Cần access token còn hạn để nhận thông báo hỗ trợ", Map.of());
    }
}
