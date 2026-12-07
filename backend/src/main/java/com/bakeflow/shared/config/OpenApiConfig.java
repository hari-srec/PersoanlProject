package com.bakeflow.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI document metadata (NFR-43). Served at {@code /v3/api-docs}, Swagger UI at {@code /swagger-ui.html}. */
@Configuration
public class OpenApiConfig {

    static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    OpenAPI bakeFlowOpenApi(ObjectProvider<BuildProperties> buildProperties) {
        String version = buildProperties.getIfAvailable() != null
                ? buildProperties.getIfAvailable().getVersion()
                : "dev";
        return new OpenAPI()
                .info(new Info()
                        .title("BakeFlow API")
                        .version(version)
                        .description("Multi-branch bakery management platform. Errors use RFC 9457 Problem Details "
                                + "(see documentation/04-api-documentation/error-response-format.md). Most endpoints "
                                + "need a staff access token from POST /api/v1/auth/staff/login (Authorize button)."))
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Staff access token (15 minutes). Public endpoints ignore it.")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
