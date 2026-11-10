package org.backend.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix="app.chat",name="enabled",havingValue="true",matchIfMissing=true)
public class ChatRealtime extends TextWebSocketHandler {
    private final ChatSocketAuthentication authentication;
    private final ChatRepository repository;
    private final ChatProperties properties;
    private final ObjectMapper mapper;
    private final Map<String,Client> clients=new ConcurrentHashMap<>();
    private final Object presenceLock=new Object();

    private static class Client {
        final WebSocketSession session;
        final Instant openedAt=Instant.now();
        volatile Instant lastSeen=openedAt;
        volatile ChatSocketAuthentication.Access access;
        Client(WebSocketSession session) { this.session=new ConcurrentWebSocketSessionDecorator(session,5000,65536); }
    }

    @Override public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        if(clients.size()>=1000) { session.close(CloseStatus.POLICY_VIOLATION); return; }
        session.setTextMessageSizeLimit(16384);
        session.setBinaryMessageSizeLimit(0);
        clients.put(session.getId(),new Client(session));
    }

    @Override protected void handleTextMessage(WebSocketSession session,TextMessage message) {
        Client client=clients.get(session.getId());
        if(client==null) return;
        try {
            var frame=mapper.readTree(message.getPayload());
            String type=frame.path("type").asText();
            if(client.access==null) {
                if(!"AUTH".equals(type) || Duration.between(client.openedAt,Instant.now()).toSeconds()>10) {
                    close(client,"AUTH_REQUIRED"); return;
                }
                var access=authentication.authenticate(frame.path("token").asText(null));
                synchronized(presenceLock) {
                    long count=clients.values().stream().filter(c->c.access!=null && c.access.userId()==access.userId()).count();
                    if(count>=Math.max(1,properties.getMaxConnectionsPerUser())) { close(client,"TOO_MANY_CONNECTIONS"); return; }
                    client.access=access;
                    client.lastSeen=Instant.now();
                    send(client,"ready",Map.of("userId",access.userId(),"heartbeatSeconds",20,"timeoutSeconds",60));
                    if(count==0) presence(access.userId());
                }
            } else if(!client.access.expiresAt().isAfter(Instant.now())) {
                close(client,"TOKEN_EXPIRED");
            } else if("PING".equals(type)) {
                client.lastSeen=Instant.now();
                send(client,"pong",Map.of("serverTime",Instant.now()));
            } else {
                send(client,"error",Map.of("code","UNSUPPORTED_FRAME","message","Send messages through the REST API"));
            }
        } catch(Exception e) { close(client,"INVALID_AUTH_OR_FRAME"); }
    }

    public boolean isOnline(long userId) {
        Instant now=Instant.now();
        return clients.values().stream().anyMatch(c->c.access!=null && c.access.userId()==userId
                && c.session.isOpen() && c.access.expiresAt().isAfter(now) && c.lastSeen.plusSeconds(60).isAfter(now));
    }

    @TransactionalEventListener
    public void afterCommit(Event event) {
        deliver(event);
    }
    void deliver(Event event) {
        for(var client:clients.values()) if(client.access!=null && event.recipients().contains(client.access.userId())) {
            if(!client.access.expiresAt().isAfter(Instant.now())) close(client,"TOKEN_EXPIRED");
            else send(client,event.type(),event.data());
        }
    }

    private void presence(long userId) {
        try { deliver(new Event(repository.peers(userId),"presence.changed",Map.of("userId",userId,"online",isOnline(userId)))); }
        catch(RuntimeException e) { log.warn("Unable to refresh recruitment chat presence"); }
    }

    @Scheduled(fixedDelay=5000,initialDelay=5000)
    void heartbeat() {
        Instant now=Instant.now();
        var availability=new java.util.HashMap<Long,Boolean>();
        for(var client:clients.values()) {
            if(client.access==null) {
                if(client.openedAt.plusSeconds(10).isBefore(now)) close(client,"AUTH_REQUIRED");
            } else if(!client.access.expiresAt().isAfter(now)) close(client,"TOKEN_EXPIRED");
            else if(client.lastSeen.plusSeconds(60).isBefore(now)) close(client,"HEARTBEAT_TIMEOUT");
            else {
                boolean active;
                try { active=availability.computeIfAbsent(client.access.userId(),authentication::available); }
                catch(RuntimeException e) { close(client,"AUTH_CHECK_UNAVAILABLE"); continue; }
                if(!active) close(client,"ACCOUNT_UNAVAILABLE");
            }
        }
    }

    private void send(Client client,String type,Object data) {
        try { client.session.sendMessage(new TextMessage(mapper.writeValueAsString(new SocketFrame(type,data)))); }
        catch(IOException|RuntimeException e) { close(client,"CONNECTION_CLOSED"); }
    }
    private void close(Client client,String reason) {
        remove(client.session.getId());
        try { client.session.close(new CloseStatus(1008,reason)); } catch(IOException ignored) { }
    }
    private void remove(String id) {
        synchronized(presenceLock) {
            Client removed=clients.remove(id);
            if(removed!=null && removed.access!=null && !isOnline(removed.access.userId())) presence(removed.access.userId());
        }
    }
    @Override public void afterConnectionClosed(WebSocketSession session,CloseStatus status) { remove(session.getId()); }
    @Override public void handleTransportError(WebSocketSession session,Throwable error) {
        Client client=clients.get(session.getId());
        if(client!=null) close(client,"TRANSPORT_ERROR");
    }
}
