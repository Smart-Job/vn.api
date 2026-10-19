package org.backend.interview.videosdk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.backend.interview.config.VideoSdkProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Gọi REST API của VideoSDK và ký token. Mọi lỗi được ném {@link VideoSdkException}, không trả null.
 */
@Slf4j
@Component
public class VideoSdkClient {
    private static final int MIN_SECRET_BYTES = 32;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final VideoSdkProperties properties;
    private final RestClient restClient;

    public VideoSdkClient(VideoSdkProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getTimeout());
        requestFactory.setReadTimeout(properties.getTimeout());
        this.restClient = restClientBuilder.baseUrl(properties.getBaseUrl()).requestFactory(requestFactory).build();
    }

    @PostConstruct
    void validateSecret() {
        if (properties.isConfigured() && properties.getSecret().getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("app.videosdk.secret must be at least " + MIN_SECRET_BYTES
                    + " bytes to sign HS256 tokens");
        }
    }

    /**
     * Tạo phòng tự kết thúc + vô hiệu sau {@code autoCloseMinutes} phút, kèm webhook nếu đã cấu hình.
     */
    public String createRoom(long autoCloseMinutes) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("autoCloseConfig", Map.of("type", VideoSdkConstant.AUTO_CLOSE_TYPE,
                "duration", Math.max(1, autoCloseMinutes)));
        if (StringUtils.hasText(properties.getWebhookUrl())) {
            body.put("webhook", Map.of("endPoint", webhookEndpoint(), "events", VideoSdkConstant.WEBHOOK_EVENTS));
        }
        JsonNode response = call("create room", () -> restClient.post().uri("/v2/rooms")
                .header(HttpHeaders.AUTHORIZATION, serverToken())
                .contentType(MediaType.APPLICATION_JSON).body(body)
                .retrieve().body(JsonNode.class));
        String roomId = response == null ? null : response.path("roomId").asText(null);
        if (!StringUtils.hasText(roomId)) throw new VideoSdkException("VideoSDK create room returned no roomId");
        return roomId;
    }

    /** Kết thúc phiên đang chạy, đưa mọi người ra khỏi phòng. */
    public void endSession(String roomId) {
        call("end session", () -> restClient.post().uri("/v2/sessions/end")
                .header(HttpHeaders.AUTHORIZATION, serverToken())
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("roomId", roomId))
                .retrieve().toBodilessEntity());
    }

    public void deactivateRoom(String roomId) {
        call("deactivate room", () -> restClient.post().uri("/v2/rooms/deactivate")
                .header(HttpHeaders.AUTHORIZATION, serverToken())
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("roomId", roomId))
                .retrieve().toBodilessEntity());
    }

    public List<VideoSdkSession> listSessions(String roomId) {
        List<VideoSdkSession> sessions = new ArrayList<>();
        for (int page = 1; ; page++) {
            int current = page;
            JsonNode response = call("list sessions", () -> restClient.get()
                    .uri(uri -> uri.path("/v2/sessions/").queryParam("roomId", roomId).queryParam("page", current)
                            .queryParam("perPage", VideoSdkConstant.SESSIONS_PAGE_SIZE).build())
                    .header(HttpHeaders.AUTHORIZATION, serverToken())
                    .retrieve().body(JsonNode.class));
            JsonNode data = response == null ? null : response.path("data");
            if (data == null || !data.isArray() || data.isEmpty()) break;
            data.forEach(session -> sessions.add(toSession(session)));
            int lastPage = response.path("pageInfo").path("lastPage").asInt(page);
            if (page >= lastPage) break;
        }
        return sessions;
    }

    /** Khóa công khai RSA để kiểm chữ ký webhook, dạng PEM. */
    public String fetchPublicKey() {
        String body = call("fetch public key", () -> restClient.get().uri("/v2/public/rsa-public-key")
                .retrieve().body(String.class));
        if (body == null) throw new VideoSdkException("VideoSDK returned empty public key");
        String trimmed = body.trim();
        if (trimmed.startsWith("{")) {
            try {
                JsonNode node = JSON.readTree(trimmed);
                for (String field : List.of("publicKey", "public_key", "key", "data")) {
                    if (node.path(field).isTextual()) return node.path(field).asText();
                }
            } catch (Exception exception) {
                throw new VideoSdkException("Cannot parse VideoSDK public key", exception);
            }
            throw new VideoSdkException("VideoSDK public key response has no key field");
        }
        return trimmed;
    }

    /**
     * Token vào phòng: chỉ dùng được cho đúng {@code roomId} với đúng {@code participantId}, hết hạn ở {@code expiresAt}.
     */
    public String participantToken(String roomId, String participantId, Instant expiresAt) {
        Map<String, Object> claims = baseClaims(VideoSdkConstant.ROLE_RTC);
        claims.put("roomId", roomId);
        claims.put("participantId", participantId);
        return sign(claims, expiresAt);
    }

    public String serverToken() {
        return sign(baseClaims(VideoSdkConstant.ROLE_CRAWLER),
                Instant.now().plusSeconds(VideoSdkConstant.SERVER_TOKEN_TTL_SECONDS));
    }

    public String webhookEndpoint() {
        String url = properties.getWebhookUrl().endsWith("/")
                ? properties.getWebhookUrl().substring(0, properties.getWebhookUrl().length() - 1)
                : properties.getWebhookUrl();
        return url + "/" + properties.getWebhookSecret();
    }

    /** Giờ trong payload VideoSDK: chuỗi ISO-8601, hoặc epoch millis. */
    public static Instant parseTime(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) return null;
        if (node.isNumber()) return Instant.ofEpochMilli(node.asLong());
        String text = node.asText();
        if (!StringUtils.hasText(text)) return null;
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private Map<String, Object> baseClaims(String role) {
        if (!properties.isConfigured()) throw new VideoSdkException("VideoSDK is not configured");
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("apikey", properties.getApiKey());
        claims.put("permissions", List.of(VideoSdkConstant.PERMISSION_ALLOW_JOIN));
        claims.put("version", VideoSdkConstant.TOKEN_VERSION);
        claims.put("roles", List.of(role));
        return claims;
    }

    private String sign(Map<String, Object> claims, Instant expiresAt) {
        SecretKey key = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
        return Jwts.builder().claims(claims)
                .issuedAt(new Date())
                .expiration(Date.from(expiresAt))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    private VideoSdkSession toSession(JsonNode session) {
        List<VideoSdkSession.Participant> participants = new ArrayList<>();
        session.path("participants").forEach(participant -> {
            List<VideoSdkSession.TimeLog> timelog = new ArrayList<>();
            participant.path("timelog").forEach(log -> timelog.add(
                    new VideoSdkSession.TimeLog(parseTime(log.path("start")), parseTime(log.path("end")))));
            participants.add(new VideoSdkSession.Participant(participant.path("participantId").asText(null), timelog));
        });
        return new VideoSdkSession(session.path("id").asText(null), parseTime(session.path("start")),
                parseTime(session.path("end")), participants);
    }

    private <T> T call(String action, Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientException exception) {
            throw new VideoSdkException("VideoSDK " + action + " failed: " + exception.getMessage(), exception);
        }
    }
}
