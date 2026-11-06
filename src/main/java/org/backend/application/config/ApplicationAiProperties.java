package org.backend.application.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.application.ai")
public class ApplicationAiProperties {
    private boolean enabled = true;
    private int maxOutputTokens = 4096;
    private String thinkingLevel = "low";
}
