package com.playground.commerce.dto.coupon;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Previews a coupon against the caller's current cart. Does not consume a redemption. */
@Schema(description = "Coupon code to evaluate against the caller's active cart")
public record ApplyCouponRequest(
        @Schema(example = "SAVE10")
        @NotBlank(message = "Coupon code is required")
        @Size(max = 40, message = "Coupon code must not exceed 40 characters")
        String code) {

    /** Codes are stored uppercase; normalise so {@code save10} and {@code SAVE10} behave alike. */
    public ApplyCouponRequest {
        code = code == null ? null : code.trim();
    }
}
