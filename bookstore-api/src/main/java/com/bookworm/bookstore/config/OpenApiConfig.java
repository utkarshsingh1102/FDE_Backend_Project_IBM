package com.bookworm.bookstore.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** springdoc metadata: served at /v3/api-docs and /swagger-ui.html. The contract itself is docs/openapi.yaml. */
@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI bookwormOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Book Worm e-Bookstore API")
                        .version("1.0.0")
                        .description("REST API for the Book Worm online bookstore. Errors are RFC 7807 "
                                + "application/problem+json with a stable `code`."))
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("HS256 JWT from /api/v1/auth/login or /api/v1/auth/register")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
