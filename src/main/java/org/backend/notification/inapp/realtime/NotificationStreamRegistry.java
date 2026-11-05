package org.backend.notification.inapp.realtime;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.notification.inapp.config.NotificationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Các kết nối SSE đang mở trên instance này, theo người dùng (tương tự SseEmitterRegistry / phòng
 * {@code user_{id}} của Flexin). Một người có thể mở nhiều tab nên giữ danh sách.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationStreamRegistry {

    private final Map<Long, List<Stream>> emitters = new ConcurrentHashMap<>();
    private final NotificationProperties properties;

    public SseEmitter register(Long userId, Locale locale) {
        SseEmitter emitter = new SseEmitter(properties.getStreamTimeout().toMillis());
        emitter.onCompletion(() -> remove(userId, emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(error -> remove(userId, emitter));
        emitters.compute(userId, (id, list) -> {
            List<Stream> streams = list == null ? new CopyOnWriteArrayList<>() : list;
            streams.add(new Stream(emitter, locale));
            while (streams.size() > Math.max(1, properties.getMaxStreamsPerUser())) {
                streams.remove(0).emitter().complete();
            }
            return streams;
        });
        return emitter;
    }

    public boolean isOnline(Long userId) {
        return emitters.containsKey(userId);
    }

    /** Gửi cho mọi tab của người nhận đang nối vào instance này; không có thì bỏ qua (vẫn còn trong hộp thư). */
    public void send(NotificationStreamMessage message) {
        List<Stream> streams = emitters.get(message.userId());
        if (streams == null) return;
        for (Stream stream : streams) {
            try {
                stream.emitter().send(SseEmitter.event().name(message.event())
                        .data(dataForLocale(message, stream.locale())));
            } catch (IOException | IllegalStateException exception) {
                log.debug("Drop notification stream of user {}: {}", message.userId(), exception.getMessage());
                remove(message.userId(), stream.emitter());
            }
        }
    }

    static Object dataForLocale(NotificationStreamMessage message, Locale locale) {
        if (!NotificationStreamMessage.EVENT_NOTIFICATION.equals(message.event())
                || !(message.data() instanceof Map<?, ?> data)
                || !data.containsKey("notificationVi")) {
            return message.data();
        }
        Object notification = Locale.ENGLISH.getLanguage().equals(locale.getLanguage())
                ? data.get("notificationEn") : data.get("notificationVi");
        return Map.of("notification", notification, "unreadCount", data.get("unreadCount"));
    }

    @Scheduled(fixedDelayString = "${app.notification.heartbeat-interval:25s}",
            initialDelayString = "${app.notification.heartbeat-interval:25s}")
    void heartbeat() {
        emitters.forEach((userId, streams) -> streams.forEach(stream -> {
            try {
                stream.emitter().send(SseEmitter.event().comment("ping"));
            } catch (IOException | IllegalStateException exception) {
                remove(userId, stream.emitter());
            }
        }));
    }

    private void remove(Long userId, SseEmitter emitter) {
        emitters.computeIfPresent(userId, (id, list) -> {
            list.removeIf(stream -> stream.emitter() == emitter);
            return list.isEmpty() ? null : list;
        });
    }

    private record Stream(SseEmitter emitter, Locale locale) {}
}
