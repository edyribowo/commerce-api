package com.playground.commerce.dto.checkout;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Converts the caller's active cart into a pending order.
 *
 * @param couponCode optional; when present it must still be valid at this moment, independently of
 *     any earlier preview through {@code POST /api/coupons/apply}
 */
@Schema(description = "Turns the caller's cart into an order awaiting payment")
public record CheckoutRequest(
        @Schema(example = "SAVE10", description = "Optional. Re-validated at checkout time.")
        @Size(max = 40, message = "Coupon code must not exceed 40 characters")
        String couponCode,

        @Schema(example = "221B Baker Street, London, NW1 6XE")
        @NotBlank(message = "Shipping address is required")
        @Size(max = 500, message = "Shipping address must not exceed 500 characters")
        String shippingAddress) {

    public CheckoutRequest {
        couponCode = couponCode == null || couponCode.isBlank() ? null : couponCode.trim();
    }

    public boolean hasCoupon() {
        return couponCode != null;
    }
}
