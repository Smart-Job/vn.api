package org.backend.common.cache;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.cache")
public class CacheProperties {
    private Redis redis = new Redis();
    private Ttl ttl = new Ttl();

    @Getter
    @Setter
    public static class Redis {
        private String host = "localhost";
        private int port = 6379;
        private String password = "";
        private boolean ssl;
        private Duration connectTimeout = Duration.ofMillis(500);
        private Duration commandTimeout = Duration.ofSeconds(1);
        private String keyPrefix = "smartjob:v1:";
    }

    @Getter
    @Setter
    public static class Ttl {
        private long defaultSeconds = 300;
        private Map<String, Long> perCacheSeconds = new HashMap<>();
    }
}
