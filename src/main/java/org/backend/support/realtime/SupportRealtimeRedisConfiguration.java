package org.backend.support.realtime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.core.StringRedisTemplate;
import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@SupportRealtimeEnabled
@ConditionalOnProperty(prefix = "support.realtime", name = "redis-fanout-enabled", havingValue = "true")
public class SupportRealtimeRedisConfiguration {
    @Bean
    SupportRealtimeRedisFanout supportRealtimeRedisFanout(StringRedisTemplate redis, ObjectMapper json,
                                                           ApplicationEventPublisher events,
                                                           SupportRealtimeProperties settings) {
        return new SupportRealtimeRedisFanout(redis, json, events, settings.getRedisChannel());
    }

    @Bean
    RedisMessageListenerContainer supportRealtimeRedisListenerContainer(
            RedisConnectionFactory connectionFactory, SupportRealtimeRedisFanout fanout,
            SupportRealtimeProperties settings) {
        var container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(fanout, new ChannelTopic(settings.getRedisChannel()));
        return container;
    }
}
