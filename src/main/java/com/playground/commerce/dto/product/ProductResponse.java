package com.playground.commerce.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A catalogue item as seen by a client.
 *
 * <p>{@code availableQuantity} is surfaced; {@code reservedQuantity} is not. How many units are
 * held by other shoppers' pending checkouts is internal bookkeeping, and leaking it would expose
 * one customer's activity to another.
 */
@Schema(description = "Public view of a catalogue product")
public record ProductResponse(
        Long id,
        String sku,
        String name,
        String description,
        String category,
        BigDecimal price,
        @Schema(description = "Units purchasable right now, i.e. on-hand stock minus active reservations")
        int availableQuantity,
        boolean inStock,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {}
