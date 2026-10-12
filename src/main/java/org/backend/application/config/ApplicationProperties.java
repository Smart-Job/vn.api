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

    private String candidateUrl = "http://localhost:3000/applications";

    private String employerUrl = "http://localhost:3000/employer/applications";
}
