package org.backend.notification.inapp.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.notification")
public class NotificationProperties {

    /** Kết nối SSE tự đóng sau thời gian này; FE nối lại (thường kèm access token mới). */
    private Duration streamTimeout = Duration.ofMinutes(30);

    /** Gửi comment "ping" định kỳ để proxy (nginx, Cloudflare) không cắt kết nối im lặng. */
    private Duration heartbeatInterval = Duration.ofSeconds(25);

    /** Số tab / thiết bị mở cùng lúc cho một người; vượt thì đóng kết nối cũ nhất. */
    private int maxStreamsPerUser = 5;

    /**
     * Chạy nhiều instance API thì bật để thông báo đi qua Redis pub/sub tới instance đang giữ kết nối của người nhận
     * (giống Flexin publish lên topic, mỗi pod chỉ gửi cho client nối vào chính nó). Một instance thì để false.
     */
    private boolean redisFanout = false;

    private String redisChannel = "smartjob:notifications";
}
