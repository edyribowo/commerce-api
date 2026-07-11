package com.playground.commerce.dto.cart;

import com.playground.commerce.entity.cart.CartStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

/**
 * The caller's cart.
 *
 * <p>{@code checkoutBlocked} is precomputed rather than left for the client to derive: it is the
 * same predicate {@code CheckoutService} will apply, so a client that trusts it never issues a
 * checkout that is certain to fail.
 */
@Schema(description = "The caller's active cart")
public record CartResponse(
        Long id,
        CartStatus status,
        List<CartItemResponse> items,
        int totalItemCount,
        BigDecimal subtotal,
        @Schema(description = "True when at least one line cannot currently be fulfilled")
        boolean checkoutBlocked) {}
