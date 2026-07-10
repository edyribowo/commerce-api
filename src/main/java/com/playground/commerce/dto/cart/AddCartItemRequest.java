package com.playground.commerce.dto.cart;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Adds a product to the caller's active cart, or increases its quantity if already present")
public record AddCartItemRequest(
        @Schema(example = "1")
        @NotNull(message = "Product id is required")
        Long productId,

        /*
         * The upper bound is a guard against a typo'd quantity draining the catalogue's entire
         * stock into one reservation, not a real business rule.
         */
        @Schema(example = "2")
        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        @Max(value = 100, message = "Quantity must not exceed 100 per request")
        Integer quantity) {}
