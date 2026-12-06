package com.bakeflow.shared.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI document metadata (NFR-43). Served at {@code /v3/api-docs}, Swagger UI at {@code /swagger-ui.html}. */
@Configuration
public class OpenApiConfig {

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
                                + "(see documentation/04-api-documentation/error-response-format.md)."));
    }
}
