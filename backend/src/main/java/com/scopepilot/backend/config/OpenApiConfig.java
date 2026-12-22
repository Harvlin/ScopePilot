package com.scopepilot.backend.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI scopePilotOpenApi() {
        return new OpenAPI().info(new Info()
                .title("ScopePilot API")
                .version("v1")
                .description("Estimate only, not legal advice."));
    }
}
