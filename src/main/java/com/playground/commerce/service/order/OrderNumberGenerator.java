package com.playground.commerce.service.order;

import com.playground.commerce.repository.order.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Produces public order identifiers of the form {@code ORD-1A2B3C4D}.
 *
 * <p>Random rather than sequential: a sequential order number leaks total sales volume and lets
 * one customer guess another's order id. The database id remains sequential and internal.
 *
 * <p>A collision is checked for rather than assumed away. With 2^32 possibilities a clash is
 * unlikely but not impossible, and the unique constraint on {@code orders.order_number} would
 * otherwise surface it as an opaque 500 at commit time.
 */
@Component
@RequiredArgsConstructor
public class OrderNumberGenerator {

    private static final String PREFIX = "ORD-";
    private static final int RANDOM_BYTES = 4;
    private static final int MAX_ATTEMPTS = 5;

    private final OrderRepository orderRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    /** @throws IllegalStateException if a unique number could not be found, which indicates a real problem */
    public String generate() {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String candidate = PREFIX + randomHex();
            if (!orderRepository.existsByOrderNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException(
                "Could not generate a unique order number in %d attempts".formatted(MAX_ATTEMPTS));
    }

    private String randomHex() {
        byte[] bytes = new byte[RANDOM_BYTES];
        secureRandom.nextBytes(bytes);
        return HexFormat.of().withUpperCase().formatHex(bytes);
    }
}
