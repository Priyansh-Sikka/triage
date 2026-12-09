package com.triage.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI triageOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Triage API")
                .version("1.0")
                .description("""
                        Multi-channel support triage: every channel normalises into one
                        inbound shape, which is redacted, scored by the model, adjusted by
                        business rules, grouped into incidents, given a deadline and routed
                        to an agent.
                        """)
                .license(new License().name("MIT")));
    }
}
