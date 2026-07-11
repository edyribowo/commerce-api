package com.playground.commerce.dto.cart;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/**
 * A cart line.
 *
 * @param unitPrice the price snapshotted when the item entered the cart
 * @param currentPrice the product's price in the catalogue right now
 * @param priceChanged true when the catalogue price has moved since the item was added
 */
@Schema(description = "A single line in the cart")
public record CartItemResponse(
        Long id,
        Long productId,
        String productSku,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal,
        @Schema(description = "The product's price in the catalogue today")
        BigDecimal currentPrice,
        @Schema(description = "True when the catalogue price differs from the snapshotted unit price")
        boolean priceChanged,
        @Schema(description = "True when the catalogue can no longer satisfy this line's quantity")
        boolean insufficientStock) {}
