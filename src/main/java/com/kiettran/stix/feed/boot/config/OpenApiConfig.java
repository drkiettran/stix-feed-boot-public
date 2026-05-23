package com.kiettran.stix.feed.boot.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Customizes the OpenAPI specification that springdoc auto-generates from
 * controller annotations.
 *
 * <p>The springdoc starter scans every {@code @RestController}, reads
 * {@code @Operation}, {@code @Parameter}, and request/response signatures,
 * and emits the OpenAPI document at {@code /v3/api-docs} (JSON) and
 * {@code /v3/api-docs.yaml} (YAML). The Swagger UI at {@code /docs}
 * renders that document. This bean's only job is to overlay metadata that
 * cannot be inferred from controller signatures alone — title, version,
 * description, and the bearer-token security scheme that powers the
 * "Authorize" button.
 *
 * <p>The framework-free counterpart maintains a hand-written
 * {@code openapi.yaml} file at ~400 lines. Auto-generation is the larger
 * win for the boot variant; the spec cannot drift from the implementation
 * because the implementation produces it.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("STIX 2.1 Indicator Feed Processor (boot)")
                .version("1.0.0")
                .description("""
                    Spring Boot reference. Same API contract as `stix-feed-raw`.
                    
                    **Auth:** Get a Bearer token via `POST /api/v1/auth/token`, then click **Authorize**
                    above and paste it as `Bearer <token>`.
                    
                    Test users: analyst/analyst-pass, reader/reader-pass, admin/admin-pass."""))
            .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
            .components(new io.swagger.v3.oas.models.Components()
                .addSecuritySchemes("bearerAuth",
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")));
    }
}
