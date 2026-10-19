package org.backend.interview.videosdk;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.backend.interview.config.VideoSdkProperties;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VideoSdkClientTest {
    private static final String SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test
    void participantTokenIsBoundToRoomParticipantAndJoinWindow() {
        VideoSdkClient client = client(SECRET);
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);

        Claims claims = parse(client.participantToken("abcd-efgh-ijkl", "42", expiresAt));

        assertEquals("api-key", claims.get("apikey"));
        assertEquals(2, claims.get("version"));
        assertEquals(List.of("rtc"), claims.get("roles"));
        assertEquals(List.of("allow_join"), claims.get("permissions"));
        assertEquals("abcd-efgh-ijkl", claims.get("roomId"));
        assertEquals("42", claims.get("participantId"));
        assertEquals(expiresAt, claims.getExpiration().toInstant());
    }

    @Test
    void serverTokenCannotJoinRooms() {
        Claims claims = parse(client(SECRET).serverToken());

        assertEquals(List.of("crawler"), claims.get("roles"));
        assertEquals(2, claims.get("version"));
        assertEquals(null, claims.get("roomId"));
    }

    @Test
    void shortSecretFailsAtStartup() {
        assertThrows(IllegalStateException.class, () -> client("too-short").validateSecret());
    }

    @Test
    void parsesIsoAndEpochTimes() {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        assertEquals(Instant.parse("2026-10-20T02:00:00.500Z"),
                VideoSdkClient.parseTime(mapper.valueToTree("2026-10-20T02:00:00.500Z")));
        assertEquals(Instant.ofEpochMilli(1_760_000_000_000L), VideoSdkClient.parseTime(mapper.valueToTree(1_760_000_000_000L)));
    }

    private static VideoSdkClient client(String secret) {
        VideoSdkProperties properties = new VideoSdkProperties();
        properties.setApiKey("api-key");
        properties.setSecret(secret);
        return new VideoSdkClient(properties, RestClient.builder());
    }

    private static Claims parse(String token) {
        return Jwts.parser().verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).build()
                .parseSignedClaims(token).getPayload();
    }
}
