package org.backend.application.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.application")
public class ApplicationProperties {

    private int reapplyCooldownDays = 14;

    private String candidateUrl = "https://web.phhjob.click/applications";

    private String employerUrl = "https://web.phhjob.click/employer/applications";
}
