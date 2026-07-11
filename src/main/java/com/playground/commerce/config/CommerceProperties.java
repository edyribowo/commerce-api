package com.playground.commerce.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Application knobs, bound from the {@code commerce.*} block of {@code application.yml}.
 *
 * <p>Exposed as configuration rather than constants so integration tests and future CI stages
 * can shorten a token's life or disable seeding without recompiling.
 *
 * @param auth authentication settings
 * @param seed startup data-seeding settings
 */
@ConfigurationProperties(prefix = "commerce")
public record CommerceProperties(Auth auth, Seed seed) {

    /** @param tokenValidity how long an issued bearer token remains usable */
    public record Auth(Duration tokenValidity) {
        public Auth {
            if (tokenValidity == null || tokenValidity.isNegative() || tokenValidity.isZero()) {
                throw new IllegalArgumentException("commerce.auth.token-validity must be a positive duration");
            }
        }
    }

    /** @param enabled whether {@code DataSeeder} populates the database on startup */
    public record Seed(boolean enabled) {}
}
