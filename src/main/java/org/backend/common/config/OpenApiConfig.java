package org.backend.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI smartJobOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Smart Job API")
                        .description("Backend API documentation for Smart Job.")
                        .version("v1")
                        .license(new License().name("Private")));
    }
}
