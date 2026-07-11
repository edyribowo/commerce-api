package com.playground.commerce.entity.coupon;

/** How a coupon's {@code discountValue} should be interpreted. */
public enum DiscountType {

    /** {@code discountValue} is a percentage (e.g. {@code 10} means 10% off), optionally capped. */
    PERCENTAGE,

    /** {@code discountValue} is an absolute currency amount subtracted from the subtotal. */
    FIXED_AMOUNT
}
