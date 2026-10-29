package org.backend.notification.inapp.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.notification.inapp.config.NotificationProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Fan-out qua Redis pub/sub khi chạy nhiều instance (app.notification.redis-fanout=true). Mọi instance đều nhận mỗi
 * message và chỉ gửi cho kết nối SSE nối vào chính nó, như InAppNotifyListener của Flexin.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.notification", name = "redis-fanout", havingValue = "true")
public class RedisNotificationRelay {

    private final RedisConnectionFactory connectionFactory;
    private final NotificationStreamRegistry registry;
    private final NotificationProperties properties;
    private final ObjectMapper objectMapper;

    private StringRedisTemplate redisTemplate;
    private RedisMessageListenerContainer container;

    @PostConstruct
    void subscribe() {
        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
        container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(this::onMessage, new ChannelTopic(properties.getRedisChannel()));
        container.afterPropertiesSet();
        container.start();
        log.info("Notification fan-out subscribed to Redis channel {}", properties.getRedisChannel());
    }

    @PreDestroy
    void close() throws Exception {
        if (container != null) container.destroy();
    }

    /** false khi không gửi được lên Redis, để publisher gửi tại chỗ. */
    boolean publish(NotificationStreamMessage message) {
        try {
            redisTemplate.convertAndSend(properties.getRedisChannel(), objectMapper.writeValueAsString(message));
            return true;
        } catch (JsonProcessingException | RuntimeException exception) {
            log.warn("Cannot publish notification to Redis for user {}: {}", message.userId(), exception.getMessage());
            return false;
        }
    }

    private void onMessage(Message message, byte[] pattern) {
        try {
            registry.send(objectMapper.readValue(new String(message.getBody(), StandardCharsets.UTF_8),
                    NotificationStreamMessage.class));
        } catch (JsonProcessingException exception) {
            log.warn("Ignore malformed notification message: {}", exception.getMessage());
        }
    }
}
