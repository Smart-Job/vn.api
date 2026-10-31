package org.backend.support.realtime;

import jakarta.annotation.PreDestroy;
import org.backend.support.exception.SupportException;
import org.backend.support.model.SupportTypes.Mode;
import org.backend.support.security.SupportAccessPolicy;
import org.springframework.context.event.EventListener;
import org.springframework.context.SmartLifecycle;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.backend.support.realtime.SupportChangePublisher.*;

/** Local-instance, bounded SSE invalidations. REST remains the authoritative history/recovery channel. */
@Component
@SupportRealtimeEnabled
public class SupportStreamBroker implements SmartLifecycle {
    public record ClientChange(UUID eventId, Type type, String conversationId, long stateVersion,
                               String lastMessageSeq, String lastEventSeq) { }
    public record Ready(String protocol, boolean resyncRequired, long refreshIntervalMillis) { }
    private record Frame(String eventName, String id, Object data) { }

    private final SupportAccessPolicy policy;
    private final SupportStreamAuthorization authorization;
    private final SupportRealtimeProperties settings;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final ThreadPoolExecutor senders;
    private final ScheduledThreadPoolExecutor timer;
    private final AtomicBoolean stopped = new AtomicBoolean();

    public SupportStreamBroker(SupportAccessPolicy policy, SupportStreamAuthorization authorization, SupportRealtimeProperties settings) {
        this.policy = policy; this.authorization = authorization; this.settings = settings;
        settings.validate();
        senders = new ThreadPoolExecutor(settings.getSenderThreads(), settings.getSenderThreads(), 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(settings.getSenderQueueCapacity()), daemon("support-stream-sender"), new ThreadPoolExecutor.AbortPolicy());
        timer = new ScheduledThreadPoolExecutor(1, daemon("support-stream-timer"));
        timer.setRemoveOnCancelPolicy(true);
        timer.scheduleAtFixedRate(this::heartbeat, settings.getHeartbeatMillis(), settings.getHeartbeatMillis(), TimeUnit.MILLISECONDS);
    }

    private static ThreadFactory daemon(String name) {
        return work -> { Thread thread = new Thread(work, name); thread.setDaemon(true); return thread; };
    }

    public SseEmitter open(Mode mode, String authorizationHeader, String origin) {
        if (origin != null && !settings.getAllowedOrigins().contains(origin)) {
            throw SupportException.forbidden("SUPPORT_STREAM_ORIGIN_DENIED", "Origin chưa được cho phép nhận thông báo hỗ trợ");
        }
        var actor = policy.actor(mode, null);
        String token = authorization.bearer(authorizationHeader);
        Instant tokenExpiration = authorization.expiresAt(token, actor.id(), mode);
        long duration = Math.min(settings.getMaxConnectionMillis(), Duration.between(Instant.now(), tokenExpiration).toMillis());
        if (duration <= 0) throw new SupportException(HttpStatus.UNAUTHORIZED,"SUPPORT_STREAM_EXPIRED","Access token đã hết hạn",Map.of());
        Session session = new Session(actor.id(), mode, token, Instant.now().plusMillis(duration), createEmitter(duration));
        synchronized (sessions) {
            if (stopped.get()) throw new SupportException(HttpStatus.SERVICE_UNAVAILABLE,"SUPPORT_STREAM_STOPPED","Kênh thông báo đang dừng",Map.of());
            long personal = sessions.values().stream().filter(s -> s.actorId == actor.id()).count();
            if (sessions.size() >= settings.getMaxConnections() || personal >= settings.getMaxConnectionsPerUser()) {
                throw new SupportException(HttpStatus.TOO_MANY_REQUESTS,"SUPPORT_STREAM_LIMIT","Đã đạt giới hạn kết nối thông báo, hãy đóng tab cũ hoặc thử lại sau",Map.of());
            }
            sessions.put(session.id, session);
        }
        session.emitter.onCompletion(() -> session.close(false));
        session.emitter.onError(error -> session.close(false));
        session.emitter.onTimeout(() -> session.close(true));
        try {
            session.expiry = timer.schedule(() -> session.close(true), duration, TimeUnit.MILLISECONDS);
            if (session.closed.get()) session.expiry.cancel(false);
        } catch (RejectedExecutionException stopping) {
            session.close(true);
            throw new SupportException(HttpStatus.SERVICE_UNAVAILABLE,"SUPPORT_STREAM_STOPPED","Kênh thông báo đang dừng",Map.of());
        }
        session.offer(new Frame("support.ready", null, new Ready("support-sse-v1", true, 10_000)));
        return session.emitter;
    }

    protected SseEmitter createEmitter(long duration) { return new SseEmitter(duration); }

    @EventListener
    public void changed(CommittedChange change) {
        dispatch(change);
    }

    @EventListener
    public void relayed(SupportRealtimeRedisFanout.RelayedChange change) {
        dispatch(change.change());
    }

    private void dispatch(CommittedChange change) {
        if (stopped.get()) return;
        ClientChange payload = new ClientChange(change.eventId(), change.type(), Long.toString(change.conversationId()),
                change.stateVersion(), Long.toString(change.lastMessageSeq()), Long.toString(change.lastEventSeq()));
        Frame frame = new Frame("support.changed", change.eventId().toString(), payload);
        for (Session session : snapshot()) {
            boolean recipient;
            if (change.type() == Type.READ_STATE_CHANGED) {
                recipient = Objects.equals(change.readerId(), session.actorId) && change.readerMode() == session.mode;
            } else if (session.mode == Mode.ADMIN) {
                // New/unassigned requests and lifecycle changes update the shared queue for every Admin.
                // Once a request is assigned, message changes go only to its current assignee.
                recipient = !change.messageCreated() || change.assignedAdminId() == null || !change.assignedAdminEligible()
                        || Objects.equals(change.assignedAdminId(), session.actorId);
            } else {
                recipient = session.actorId == change.requesterId();
            }
            if (recipient) session.offer(frame);
        }
    }

    private List<Session> snapshot() {
        synchronized (sessions) { return List.copyOf(sessions.values()); }
    }

    private void heartbeat() {
        if (stopped.get()) return;
        for (Session session : snapshot()) if (session.pending.isEmpty()) session.offer(new Frame(null, null, null));
    }

    public int connectionCount() { synchronized (sessions) { return sessions.size(); } }

    private final class Session {
        private final UUID id = UUID.randomUUID();
        private final long actorId;
        private final Mode mode;
        private volatile String token; // Memory only; never a DTO, log entry, URI or persistence field.
        private final Instant expiresAt;
        private final SseEmitter emitter;
        private final BlockingQueue<Frame> pending = new ArrayBlockingQueue<>(settings.getMaxPendingPerConnection());
        private final AtomicBoolean draining = new AtomicBoolean();
        private final AtomicBoolean closed = new AtomicBoolean();
        private volatile ScheduledFuture<?> expiry;

        private Session(long actorId, Mode mode, String token, Instant expiresAt, SseEmitter emitter) {
            this.actorId = actorId; this.mode = mode; this.token = token; this.expiresAt = expiresAt; this.emitter = emitter;
        }

        private void offer(Frame frame) {
            if (closed.get()) return;
            if (!pending.offer(frame)) { close(true); return; }
            startDrain();
        }

        private void startDrain() {
            if (closed.get() || !draining.compareAndSet(false, true)) return;
            try { senders.execute(this::drain); }
            catch (RejectedExecutionException full) { draining.set(false); close(true); }
        }

        private void drain() {
            try {
                Frame frame;
                while (!closed.get() && (frame = pending.poll()) != null) {
                    if (!Instant.now().isBefore(expiresAt) || !authorization.current(token, actorId, mode)) { close(true); break; }
                    if (closed.get() || !Instant.now().isBefore(expiresAt)) { close(true); break; }
                    if (frame.eventName() == null) emitter.send(SseEmitter.event().comment("keepalive"));
                    else {
                        var event = SseEmitter.event().name(frame.eventName()).data(frame.data(), MediaType.APPLICATION_JSON);
                        if (frame.id() != null) event.id(frame.id());
                        emitter.send(event);
                    }
                }
            } catch (IOException disconnected) {
                close(false); // The servlet container owns the error dispatch for a failed write.
            } catch (RuntimeException unavailable) {
                close(true);
            } finally {
                draining.set(false);
                if (!pending.isEmpty() && !closed.get()) startDrain();
            }
        }

        private void close(boolean completeTransport) {
            if (!closed.compareAndSet(false, true)) return;
            synchronized (sessions) { sessions.remove(id); }
            token = null;
            pending.clear();
            ScheduledFuture<?> task = expiry;
            if (task != null) task.cancel(false);
            if (completeTransport) try { emitter.complete(); } catch (RuntimeException ignored) { }
        }
    }

    @PreDestroy
    @Override
    public void stop() {
        if (!stopped.compareAndSet(false, true)) return;
        for (Session session : snapshot()) session.close(true);
        timer.shutdownNow();
        senders.shutdownNow();
    }
    @Override public void start() { }
    @Override public boolean isRunning() { return !stopped.get(); }
    @Override public int getPhase() { return Integer.MAX_VALUE; } // Close streams before Tomcat graceful shutdown waits for requests.
}
