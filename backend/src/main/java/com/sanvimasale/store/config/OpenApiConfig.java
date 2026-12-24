package com.sanvimasale.store.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI sanviMasaleOpenAPI(AppProperties appProperties) {
        return new OpenAPI()
                .info(new Info()
                        .title(appProperties.name() + " API")
                        .version(appProperties.version())
                        .description("Centralized REST API for the single-vendor e-commerce platform. " +
                                "Phase 5 adds authentication/authorization endpoints."))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT access token")))
                .servers(List.of(new Server().url("/")));
    }
}
