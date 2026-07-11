package com.playground.commerce.service.coupon;

import java.math.BigDecimal;

/**
 * A validated coupon and the discount it yields, passed between services.
 *
 * <p>Not a DTO — it never reaches a controller. It exists so {@code CheckoutService} can receive
 * a coupon's <em>outcome</em> without re-running the validation rules or reaching for the entity.
 *
 * @param couponId the coupon to redeem once payment succeeds
 * @param code the code as stored, for display on the order
 * @param discountAmount already clamped to the coupon's cap and to the subtotal
 */
public record AppliedCoupon(Long couponId, String code, BigDecimal discountAmount) {}
