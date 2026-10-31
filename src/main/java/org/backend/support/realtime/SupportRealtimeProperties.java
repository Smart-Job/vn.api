package org.backend.support.realtime;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.util.List;

@Component
@SupportRealtimeEnabled
@ConfigurationProperties(prefix = "support.realtime")
public class SupportRealtimeProperties {
    private List<String> allowedOrigins = List.of();
    private int maxConnections = 200;
    private int maxConnectionsPerUser = 4;
    private int maxPendingPerConnection = 32;
    private int senderThreads = 4;
    private int senderQueueCapacity = 256;
    private long heartbeatMillis = 5_000;
    private long maxConnectionMillis = 300_000;
    private boolean redisFanoutEnabled;
    private String redisChannel = "smartjob:support:realtime";

    public void validate() {
        if (maxConnections < 1 || maxConnections > 2_000 || maxConnectionsPerUser < 1 || maxConnectionsPerUser > 20
                || maxPendingPerConnection < 1 || maxPendingPerConnection > 256 || senderThreads < 1 || senderThreads > 16
                || senderQueueCapacity < 1 || senderQueueCapacity > 2_000 || heartbeatMillis < 1_000 || heartbeatMillis > 30_000
                || maxConnectionMillis < 1_000 || maxConnectionMillis > 900_000
                || (redisFanoutEnabled && (redisChannel == null || !redisChannel.matches("[A-Za-z0-9:_-]{1,128}")))) {
            throw new IllegalArgumentException("Invalid bounded support realtime settings");
        }
        for (String origin : allowedOrigins) {
            URI uri;
            try { uri = URI.create(origin); }
            catch (RuntimeException invalid) { throw new IllegalArgumentException("Support origins must be exact HTTP(S) origins"); }
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) || uri.getHost() == null
                    || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || !uri.getRawPath().isEmpty() || origin.contains("*") || uri.getPort() > 65_535) {
                throw new IllegalArgumentException("Support origins must be exact HTTP(S) origins without path or wildcard");
            }
        }
    }
    public List<String> getAllowedOrigins() { return allowedOrigins; }
    public void setAllowedOrigins(List<String> value) { allowedOrigins = List.copyOf(value); }
    public int getMaxConnections() { return maxConnections; }
    public void setMaxConnections(int value) { maxConnections = value; }
    public int getMaxConnectionsPerUser() { return maxConnectionsPerUser; }
    public void setMaxConnectionsPerUser(int value) { maxConnectionsPerUser = value; }
    public int getMaxPendingPerConnection() { return maxPendingPerConnection; }
    public void setMaxPendingPerConnection(int value) { maxPendingPerConnection = value; }
    public int getSenderThreads() { return senderThreads; }
    public void setSenderThreads(int value) { senderThreads = value; }
    public int getSenderQueueCapacity() { return senderQueueCapacity; }
    public void setSenderQueueCapacity(int value) { senderQueueCapacity = value; }
    public long getHeartbeatMillis() { return heartbeatMillis; }
    public void setHeartbeatMillis(long value) { heartbeatMillis = value; }
    public long getMaxConnectionMillis() { return maxConnectionMillis; }
    public void setMaxConnectionMillis(long value) { maxConnectionMillis = value; }
    public boolean isRedisFanoutEnabled() { return redisFanoutEnabled; }
    public void setRedisFanoutEnabled(boolean value) { redisFanoutEnabled = value; }
    public String getRedisChannel() { return redisChannel; }
    public void setRedisChannel(String value) { redisChannel = value; }
}
