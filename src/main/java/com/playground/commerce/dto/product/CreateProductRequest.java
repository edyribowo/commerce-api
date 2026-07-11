package com.playground.commerce.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Payload for creating a catalogue product")
public record CreateProductRequest(
        @Schema(example = "SKU-LAPTOP-001")
        @NotBlank(message = "SKU is required")
        @Size(max = 40, message = "SKU must not exceed 40 characters")
        String sku,

        @Schema(example = "Aurora 14 Laptop")
        @NotBlank(message = "Name is required")
        @Size(max = 160, message = "Name must not exceed 160 characters")
        String name,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        @Schema(example = "Electronics")
        @NotBlank(message = "Category is required")
        @Size(max = 60, message = "Category must not exceed 60 characters")
        String category,

        /*
         * DecimalMin is inclusive="false": a product may be free of charge in principle, but a
         * zero price interacts badly with percentage coupons and minimum-purchase thresholds, so
         * it is disallowed until there is a reason to support it.
         */
        @Schema(example = "1299.99")
        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.00", inclusive = false, message = "Price must be greater than zero")
        @Digits(integer = 10, fraction = 2, message = "Price must have at most 2 decimal places")
        BigDecimal price,

        @Schema(example = "25")
        @NotNull(message = "Stock quantity is required")
        @PositiveOrZero(message = "Stock quantity must not be negative")
        Integer stockQuantity) {}
