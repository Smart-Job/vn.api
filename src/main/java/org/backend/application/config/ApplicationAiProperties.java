package org.backend.application.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.application.ai")
public class ApplicationAiProperties {
    private boolean enabled = true;
    private int maxOutputTokens = 8192;
    private String thinkingLevel = "low";
    private Duration callTimeout = Duration.ofSeconds(75);
    private Duration maxDuration = Duration.ofMinutes(5);
    private Duration staleAfter = Duration.ofMinutes(7);
    private int maxAttempts = 2;
}
