package com.playground.commerce.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI document and Swagger UI.
 *
 * <p>Declaring the bearer scheme globally makes the "Authorize" button work: paste a token from
 * {@code /api/auth/login} once and every protected endpoint becomes callable from the browser.
 * The generated {@code /v3/api-docs} is also the contract a future AI agent would read to
 * synthesise API tests, so it is worth keeping accurate.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI commerceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Commerce API")
                        .version("v1")
                        .description(
                                """
                                A backend playground for SDET automation and AI-assisted software quality engineering.

                                The business domains are intentionally interdependent — Checkout depends on Cart,
                                Coupon, Inventory and Order; Payment depends on Order, Inventory and Coupon — so that
                                a change in one domain has a traceable regression surface in the others.

                                **Getting started:** call `POST /api/auth/login` with the seeded demo credentials
                                (`demo@commerce.io` / `Password123!`), then click **Authorize** and paste the token.
                                """)
                        .contact(new Contact().name("Commerce API Playground"))
                        .license(new License().name("MIT")))
                // Relative rather than absolute, so the "Try it out" button targets whatever host
                // and port actually served this document. Hard-coding a port breaks the moment the
                // app moves off it.
                .servers(List.of(new Server().url("/").description("This server")))
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .description("Opaque token issued by POST /api/auth/login")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
