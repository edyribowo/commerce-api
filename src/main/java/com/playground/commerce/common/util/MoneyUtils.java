package com.playground.commerce.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Every monetary value in this application passes through here.
 *
 * <p>Money is {@link BigDecimal} at scale 2 with {@link RoundingMode#HALF_UP}. Centralising
 * that decision means a rounding bug can only ever live in one file — which makes this class
 * a deliberately high-value target for mutation testing and risk analysis experiments.
 */
public final class MoneyUtils {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    public static final BigDecimal ZERO = normalize(BigDecimal.ZERO);

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private MoneyUtils() {
        throw new AssertionError("Utility class must not be instantiated");
    }

    /** Rounds to the canonical money scale. Null-safe: {@code null} becomes zero. */
    public static BigDecimal normalize(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(SCALE, ROUNDING) : value.setScale(SCALE, ROUNDING);
    }

    /** Unit price multiplied by a quantity. */
    public static BigDecimal multiply(BigDecimal unitPrice, int quantity) {
        return normalize(unitPrice.multiply(BigDecimal.valueOf(quantity)));
    }

    /** {@code percentage}% of {@code base}, e.g. {@code percentageOf(200, 10) == 20.00}. */
    public static BigDecimal percentageOf(BigDecimal base, BigDecimal percentage) {
        return normalize(base.multiply(percentage).divide(ONE_HUNDRED, SCALE, ROUNDING));
    }

    /** The smaller of two amounts. Used to clamp a discount to its configured ceiling. */
    public static BigDecimal min(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) <= 0 ? normalize(a) : normalize(b);
    }

    /** Never lets an amount fall below zero — a discount must not turn into a credit. */
    public static BigDecimal atLeastZero(BigDecimal value) {
        return isNegative(value) ? ZERO : normalize(value);
    }

    public static boolean isNegative(BigDecimal value) {
        return value.compareTo(BigDecimal.ZERO) < 0;
    }

    /** Value comparison that ignores scale, unlike {@link BigDecimal#equals}. */
    public static boolean isGreaterThanOrEqual(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) >= 0;
    }
}
