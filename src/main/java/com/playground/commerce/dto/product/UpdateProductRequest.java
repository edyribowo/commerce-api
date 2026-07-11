package com.playground.commerce.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Full replacement of a product's mutable fields ({@code PUT} semantics).
 *
 * <p>The SKU is absent on purpose: it is the product's natural key and other records reference it.
 * {@code stockQuantity} may be lowered, but not below the units already reserved by pending
 * checkouts — {@code ProductService} enforces that and returns {@code 409}.
 */
@Schema(description = "Payload for replacing a catalogue product's mutable fields")
public record UpdateProductRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 160, message = "Name must not exceed 160 characters")
        String name,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        @NotBlank(message = "Category is required")
        @Size(max = 60, message = "Category must not exceed 60 characters")
        String category,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.00", inclusive = false, message = "Price must be greater than zero")
        @Digits(integer = 10, fraction = 2, message = "Price must have at most 2 decimal places")
        BigDecimal price,

        @NotNull(message = "Stock quantity is required")
        @PositiveOrZero(message = "Stock quantity must not be negative")
        Integer stockQuantity,

        @Schema(description = "Inactive products remain retrievable by id but cannot be added to a cart")
        @NotNull(message = "Active flag is required")
        Boolean active) {}
