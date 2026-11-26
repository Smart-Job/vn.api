package org.backend.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.backend.chat.ChatModels.Event;
import org.backend.chat.ChatModels.SocketFrame;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** Single-instance transport. Stored messages/read cursors remain authoritative after any reconnect. */
@Component
@Slf4j
@ConditionalOnProperty(prefix = "app.chat", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ChatRealtime extends TextWebSocketHandler {
    private static final int MAX_CONNECTIONS = 1000;
    private static final int MAX_TEXT_MESSAGE_BYTES = 16384;
    private static final int SEND_TIMEOUT_MILLIS = 5000;
    private static final int SEND_BUFFER_BYTES = 65536;
    private static final int AUTH_TIMEOUT_SECONDS = 10;
    private static final int HEARTBEAT_INTERVAL_SECONDS = 20;
    private static final int HEARTBEAT_TIMEOUT_SECONDS = 60;
    private static final long HEARTBEAT_CHECK_MILLIS = 5000;

    private final ChatSocketAuthentication authentication;
    private final ChatRepository repository;
    private final ChatProperties properties;
    private final ObjectMapper mapper;
    private final Map<String, Client> clients = new ConcurrentHashMap<>();
    private final Object presenceLock = new Object();

    public ChatRealtime(
            ChatSocketAuthentication authentication,
            ChatRepository repository,
            ChatProperties properties,
            ObjectMapper mapper) {
        this.authentication = authentication;
        this.repository = repository;
        this.properties = properties;
        this.mapper = mapper;
    }

    private static class Client {
        final WebSocketSession session;
        final Instant openedAt = Instant.now();
        volatile Instant lastSeen = openedAt;
        volatile ChatSocketAuthentication.Access access;

        Client(WebSocketSession session) {
            this.session = new ConcurrentWebSocketSessionDecorator(session, SEND_TIMEOUT_MILLIS, SEND_BUFFER_BYTES);
        }
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        if (clients.size() >= MAX_CONNECTIONS) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        session.setTextMessageSizeLimit(MAX_TEXT_MESSAGE_BYTES);
        session.setBinaryMessageSizeLimit(0);
        clients.put(session.getId(), new Client(session));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Client client = clients.get(session.getId());
        if (client == null) {
            return;
        }
        try {
            JsonNode frame = mapper.readTree(message.getPayload());
            String type = frame.path("type").asText();
            if (client.access == null) {
                authenticateClient(client, frame, type);
            } else {
                handleAuthenticatedFrame(client, type);
            }
        } catch (Exception exception) {
            close(client, "INVALID_AUTH_OR_FRAME");
        }
    }

    private void authenticateClient(Client client, JsonNode frame, String type) {
        long connectionAgeSeconds = Duration.between(client.openedAt, Instant.now()).toSeconds();
        if (!"AUTH".equals(type) || connectionAgeSeconds > AUTH_TIMEOUT_SECONDS) {
            close(client, "AUTH_REQUIRED");
            return;
        }

        ChatSocketAuthentication.Access access = authentication.authenticate(frame.path("token").asText(null));
        synchronized (presenceLock) {
            long connectionCount = clients.values().stream()
                    .filter(connection -> connection.access != null && connection.access.userId() == access.userId())
                    .count();
            if (connectionCount >= Math.max(1, properties.getMaxConnectionsPerUser())) {
                close(client, "TOO_MANY_CONNECTIONS");
                return;
            }
            client.access = access;
            client.lastSeen = Instant.now();
            send(client, "ready", Map.of(
                    "userId", access.userId(),
                    "heartbeatSeconds", HEARTBEAT_INTERVAL_SECONDS,
                    "timeoutSeconds", HEARTBEAT_TIMEOUT_SECONDS));
            if (connectionCount == 0) {
                presence(access.userId());
            }
        }
    }

    private void handleAuthenticatedFrame(Client client, String type) {
        if (!client.access.expiresAt().isAfter(Instant.now())) {
            close(client, "TOKEN_EXPIRED");
        } else if ("PING".equals(type)) {
            client.lastSeen = Instant.now();
            send(client, "pong", Map.of("serverTime", Instant.now()));
        } else {
            send(client, "error", Map.of(
                    "code", "UNSUPPORTED_FRAME", "message", "Send messages through the REST API"));
        }
    }

    public boolean isOnline(long userId) {
        Instant now = Instant.now();
        return clients.values().stream().anyMatch(client ->
                client.access != null && client.access.userId() == userId
                        && client.session.isOpen() && client.access.expiresAt().isAfter(now)
                        && client.lastSeen.plusSeconds(HEARTBEAT_TIMEOUT_SECONDS).isAfter(now));
    }

    @TransactionalEventListener
    public void afterCommit(Event event) {
        deliver(event);
    }

    void deliver(Event event) {
        for (Client client : clients.values()) {
            if (client.access == null || !event.recipients().contains(client.access.userId())) {
                continue;
            }
            if (!client.access.expiresAt().isAfter(Instant.now())) {
                close(client, "TOKEN_EXPIRED");
            } else {
                send(client, event.type(), event.data());
            }
        }
    }

    private void presence(long userId) {
        try {
            deliver(new Event(repository.peers(userId), "presence.changed",
                    Map.of("userId", userId, "online", isOnline(userId))));
        } catch (RuntimeException exception) {
            log.warn("Unable to refresh recruitment chat presence");
        }
    }

    @Scheduled(fixedDelay = HEARTBEAT_CHECK_MILLIS, initialDelay = HEARTBEAT_CHECK_MILLIS)
    void heartbeat() {
        Instant now = Instant.now();
        Map<Long, Boolean> availabilityByUser = new HashMap<>();
        for (Client client : clients.values()) {
            if (client.access == null) {
                if (client.openedAt.plusSeconds(AUTH_TIMEOUT_SECONDS).isBefore(now)) {
                    close(client, "AUTH_REQUIRED");
                }
                continue;
            }
            if (!client.access.expiresAt().isAfter(now)) {
                close(client, "TOKEN_EXPIRED");
                continue;
            }
            if (client.lastSeen.plusSeconds(HEARTBEAT_TIMEOUT_SECONDS).isBefore(now)) {
                close(client, "HEARTBEAT_TIMEOUT");
                continue;
            }

            boolean active;
            try {
                active = availabilityByUser.computeIfAbsent(client.access.userId(), authentication::available);
            } catch (RuntimeException exception) {
                close(client, "AUTH_CHECK_UNAVAILABLE");
                continue;
            }
            if (!active) {
                close(client, "ACCOUNT_UNAVAILABLE");
            }
        }
    }

    private void send(Client client, String type, Object data) {
        try {
            client.session.sendMessage(new TextMessage(mapper.writeValueAsString(new SocketFrame(type, data))));
        } catch (IOException | RuntimeException exception) {
            close(client, "CONNECTION_CLOSED");
        }
    }

    private void close(Client client, String reason) {
        remove(client.session.getId());
        try {
            client.session.close(new CloseStatus(1008, reason));
        } catch (IOException ignored) {
            // The client is already absent from the connection registry.
        }
    }

    private void remove(String sessionId) {
        synchronized (presenceLock) {
            Client removed = clients.remove(sessionId);
            if (removed != null && removed.access != null && !isOnline(removed.access.userId())) {
                presence(removed.access.userId());
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        remove(session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable error) {
        Client client = clients.get(session.getId());
        if (client != null) {
            close(client, "TRANSPORT_ERROR");
        }
    }
}
