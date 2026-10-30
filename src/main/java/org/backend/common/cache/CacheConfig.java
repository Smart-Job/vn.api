package org.backend.common.cache;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.TimeoutOptions;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.transaction.TransactionAwareCacheManagerProxy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.serializer.JdkSerializationRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Configuration
@EnableCaching
@EnableConfigurationProperties(CacheProperties.class)
public class CacheConfig {
    public static final String LOOKUPS = "lookups";
    public static final String PROVINCES = "provinces";
    public static final String WARDS = "wards";
    public static final String PUBLIC_POST_SEARCH = "publicPostSearch";
    public static final String PUBLIC_POST_DETAIL = "publicPostDetail";
    public static final String PUBLIC_TEMPLATE_SEARCH = "publicTemplateSearch";
    public static final String PUBLIC_TEMPLATE_DETAIL = "publicTemplateDetail";
    public static final String HOME_SUMMARY = "homeSummary";
    public static final String HOME_AI_MATCH = "homeAiMatch";

    @Bean
    RedisConnectionFactory cacheRedisConnectionFactory(CacheProperties properties) {
        var settings = properties.getRedis();
        RedisStandaloneConfiguration standalone = new RedisStandaloneConfiguration(settings.getHost(), settings.getPort());
        if (settings.getPassword() != null && !settings.getPassword().isBlank()) {
            standalone.setPassword(RedisPassword.of(settings.getPassword()));
        }
        ClientOptions options = ClientOptions.builder()
                .socketOptions(SocketOptions.builder().connectTimeout(settings.getConnectTimeout()).build())
                .timeoutOptions(TimeoutOptions.enabled(settings.getCommandTimeout()))
                .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                .build();
        LettuceClientConfiguration.LettuceClientConfigurationBuilder client = LettuceClientConfiguration.builder()
                .commandTimeout(settings.getCommandTimeout())
                .clientOptions(options);
        if (settings.isSsl()) {
            client.useSsl();
        }
        return new LettuceConnectionFactory(standalone, client.build());
    }

    @Bean
    CacheManager cacheManager(RedisConnectionFactory connectionFactory, CacheProperties properties) {
        RedisCacheConfiguration base = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofSeconds(properties.getTtl().getDefaultSeconds()))
                .disableCachingNullValues()
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(
                        new JdkSerializationRedisSerializer()));
        String prefix = properties.getRedis().getKeyPrefix();
        if (prefix != null && !prefix.isBlank()) {
            base = base.prefixCacheNameWith(prefix);
        }

        RedisCacheConfiguration defaultConfig = base;
        Map<String, RedisCacheConfiguration> perCache = new HashMap<>();
        properties.getTtl().getPerCacheSeconds().forEach((name, seconds) ->
                perCache.put(name, defaultConfig.entryTtl(Duration.ofSeconds(seconds))));
        RedisCacheWriter writer = RedisCacheWriter.nonLockingRedisCacheWriter(
                connectionFactory, BatchStrategies.scan(1_000));
        RedisCacheManager manager = RedisCacheManager.builder(writer)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(perCache)
                .build();
        // A rollback leaves prior entries intact; successful writes evict after commit.
        return new TransactionAwareCacheManagerProxy(new FailOpenCacheManager(manager));
    }
}
