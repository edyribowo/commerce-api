package com.playground.commerce.dto.order;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** A purchased line, as recorded at checkout. Immune to later catalogue edits. */
@Schema(description = "A single line of a placed order")
public record OrderItemResponse(
        Long id,
        Long productId,
        String productSku,
        @Schema(description = "The product's name at the time of purchase")
        String productName,
        int quantity,
        @Schema(description = "The product's price at the time of purchase")
        BigDecimal unitPrice,
        BigDecimal lineTotal) {}
