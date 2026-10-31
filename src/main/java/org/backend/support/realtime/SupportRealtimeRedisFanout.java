package org.backend.support.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.io.IOException;
import java.util.UUID;

import static org.backend.support.realtime.SupportChangePublisher.CommittedChange;

/** Optional cross-instance relay. Local SSE delivery remains available if Redis is temporarily unavailable. */
public final class SupportRealtimeRedisFanout implements MessageListener {
    private static final Logger LOG = LoggerFactory.getLogger(SupportRealtimeRedisFanout.class);

    public record RelayedChange(CommittedChange change) { }
    public record Envelope(String originInstanceId, CommittedChange change) { }

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;
    private final String channel;
    private final String instanceId = UUID.randomUUID().toString();

    public SupportRealtimeRedisFanout(StringRedisTemplate redis, ObjectMapper json,
                                      ApplicationEventPublisher events, String channel) {
        this.redis = redis;
        this.json = json;
        this.events = events;
        this.channel = channel;
    }

    @EventListener
    public void publishLocalChange(CommittedChange change) {
        try {
            redis.convertAndSend(channel, json.writeValueAsString(new Envelope(instanceId, change)));
        } catch (JsonProcessingException | RuntimeException failure) {
            LOG.warn("Support realtime Redis fanout unavailable; local delivery and REST resync remain active");
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        Envelope envelope;
        try {
            envelope = json.readValue(message.getBody(), Envelope.class);
        } catch (IOException | RuntimeException malformed) {
            LOG.warn("Ignoring malformed support realtime Redis event");
            return;
        }
        if (envelope == null || envelope.change() == null || instanceId.equals(envelope.originInstanceId())) return;
        try {
            events.publishEvent(new RelayedChange(envelope.change()));
        } catch (RuntimeException unavailable) {
            LOG.warn("Support realtime event could not be delivered from Redis to local streams");
        }
    }

}
