package org.backend.agent.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import java.time.Duration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.llm")
public class LlmProperties {

    /** Wrapper nội bộ tới Gemini, request/response giữ nguyên định dạng generateContent. */
    private String baseUrl;

    private String generatePath = "/api/core-ai/llm/generate";

    /** Sinh câu trả lời văn bản từ prompt + lịch sử, không gọi hàm. */
    private String chatPath = "/api/core-ai/chat/text";

    /** Gửi qua header x-goog-api-key, chỉ đặt bằng biến môi trường. */
    private String apiKey;

    /** Bearer token cho chatPath; wrapper hiện chấp nhận để trống. */
    private String chatToken;

    /** Model suy nghĩ trước khi trả lời nên một lượt gọi có thể mất vài chục giây. */
    private Duration timeout = Duration.ofSeconds(90);

    public boolean isConfigured() {
        return StringUtils.hasText(baseUrl) && StringUtils.hasText(apiKey);
    }
}
