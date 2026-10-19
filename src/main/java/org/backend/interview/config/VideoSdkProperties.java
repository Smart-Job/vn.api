package org.backend.interview.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import java.time.Duration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.videosdk")
public class VideoSdkProperties {

    private String apiKey;

    private String secret;

    private String baseUrl = "https://api.videosdk.live";

    /** Để trống khi chạy local: tạo phòng không kèm webhook, số liệu lấy bằng đối soát. */
    private String webhookUrl;

    /** Chuỗi bí mật trên path webhook, lớp bảo vệ thứ hai cạnh chữ ký. */
    private String webhookSecret;

    private boolean verifySignature = true;

    private Duration timeout = Duration.ofSeconds(5);

    /** Chưa có api-key / secret thì không tạo được buổi ONLINE (IR-07). */
    public boolean isConfigured() {
        return StringUtils.hasText(apiKey) && StringUtils.hasText(secret);
    }
}
