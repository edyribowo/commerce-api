package com.playground.commerce.dto.coupon;

import com.playground.commerce.entity.coupon.DiscountType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/**
 * The effect a coupon would have on the caller's cart, had they checked out now.
 *
 * <p>This is a <em>preview</em>: no redemption is consumed and nothing is persisted. A coupon that
 * previews successfully can still be rejected at checkout if the cart changed in between — which is
 * precisely the kind of cross-domain race worth writing a regression test for.
 */
@Schema(description = "Preview of a coupon applied to the caller's cart")
public record CouponApplicationResponse(
        String code,
        String description,
        DiscountType discountType,
        BigDecimal discountValue,
        @Schema(description = "The cart subtotal the discount was computed against")
        BigDecimal subtotal,
        @Schema(description = "Amount the coupon takes off, already clamped to any cap and to the subtotal")
        BigDecimal discountAmount,
        @Schema(description = "subtotal - discountAmount")
        BigDecimal finalTotal) {}
