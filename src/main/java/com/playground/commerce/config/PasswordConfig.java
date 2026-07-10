package com.playground.commerce.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password hashing.
 *
 * <p>Only {@code spring-security-crypto} is on the classpath, so declaring this bean does not
 * activate a Spring Security filter chain. Authentication stays explicit and lives in
 * {@link com.playground.commerce.config.security.AuthInterceptor}.
 */
@Configuration
public class PasswordConfig {

    /**
     * BCrypt at a deliberately low strength (4 rather than the default 10).
     *
     * <p>This is a playground whose test suites will register users constantly; at strength 10
     * each hash costs ~100 ms and dominates test runtime. Never do this in production.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(4);
    }
}
