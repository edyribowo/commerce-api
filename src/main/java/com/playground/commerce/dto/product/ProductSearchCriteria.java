package com.playground.commerce.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;

/**
 * Query parameters for {@code GET /api/products/search}. Every field is optional.
 *
 * <p>The compact-constructor normalisation matters: an omitted query parameter arrives as
 * {@code null}, but a client sending {@code ?keyword=} sends an empty string. Collapsing blanks
 * to {@code null} here means the repository's {@code :keyword IS NULL} guard behaves identically
 * for both, instead of matching every product against {@code LIKE '%%'}.
 */
@Schema(description = "Optional filters for catalogue search")
public record ProductSearchCriteria(
        @Schema(description = "Matches against name, description, or SKU; case-insensitive")
        String keyword,

        @Schema(description = "Exact category match; case-insensitive", example = "Electronics")
        String category,

        @Schema(example = "50.00")
        @DecimalMin(value = "0.00", message = "Minimum price must not be negative")
        BigDecimal minPrice,

        @Schema(example = "500.00")
        @DecimalMin(value = "0.00", message = "Maximum price must not be negative")
        BigDecimal maxPrice,

        @Schema(description = "When true (default), inactive products are excluded", defaultValue = "true")
        Boolean activeOnly) {

    public ProductSearchCriteria {
        keyword = blankToNull(keyword);
        category = blankToNull(category);
        activeOnly = activeOnly == null || activeOnly;
    }

    /** True when the caller asked for a range whose bounds are inverted. */
    public boolean hasInvertedPriceRange() {
        return minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
