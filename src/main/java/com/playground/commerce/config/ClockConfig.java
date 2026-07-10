package com.playground.commerce.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Time is a dependency, not an ambient fact.
 *
 * <p>Services inject {@link Clock} instead of calling {@code Instant.now()}. A test that needs
 * an expired coupon or a stale token replaces this bean with {@code Clock.fixed(...)} rather
 * than sleeping or mutating persisted timestamps. {@link ConditionalOnMissingBean} is what lets
 * a test context override it.
 */
@Configuration
public class ClockConfig {

    @Bean
    @ConditionalOnMissingBean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
