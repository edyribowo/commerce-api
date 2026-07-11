package com.playground.commerce;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point for the Commerce API playground.
 *
 * <p>This service intentionally models a small but interconnected set of business
 * domains (auth, product, cart, coupon, checkout, payment, order) so that changes
 * to one domain have traceable, compile-time-visible consequences in others.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CommerceApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(CommerceApiApplication.class, args);
    }
}
