package com.playground.commerce.entity.coupon;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The coupon discount arithmetic and eligibility rules.
 *
 * <p>These run without Spring or a database. The rules they cover are the ones Checkout and
 * Payment both depend on, so a break here should fan out across three domains — which is the
 * behaviour a test-impact-analysis experiment is meant to predict.
 */
@DisplayName("Coupon")
class CouponTest {

    private static final Instant NOW = Instant.parse("2026-01-15T12:00:00Z");

    @Nested
    @DisplayName("calculateDiscount")
    class CalculateDiscount {

        @Test
        @DisplayName("takes the stated percentage when no cap is set")
        void percentageWithoutCap() {
            Coupon coupon = percentage("10.00", null);

            assertThat(coupon.calculateDiscount(new BigDecimal("200.00"))).isEqualByComparingTo("20.00");
        }

        @Test
        @DisplayName("clamps a percentage discount to its cap")
        void percentageClampedToCap() {
            // 10% of 1299.99 is 129.99, but the coupon caps the discount at 25.00.
            Coupon coupon = percentage("10.00", "25.00");

            assertThat(coupon.calculateDiscount(new BigDecimal("1299.99"))).isEqualByComparingTo("25.00");
        }

        @Test
        @DisplayName("leaves a percentage discount untouched when it lands below its cap")
        void percentageBelowCapIsNotClamped() {
            Coupon coupon = percentage("10.00", "25.00");

            assertThat(coupon.calculateDiscount(new BigDecimal("100.00"))).isEqualByComparingTo("10.00");
        }

        @Test
        @DisplayName("rounds half-up to two decimal places")
        void percentageRoundsHalfUp() {
            // 10% of 10.55 is 1.055, which must become 1.06 rather than 1.05.
            Coupon coupon = percentage("10.00", null);

            assertThat(coupon.calculateDiscount(new BigDecimal("10.55"))).isEqualByComparingTo("1.06");
        }

        @Test
        @DisplayName("subtracts a fixed amount as-is")
        void fixedAmount() {
            Coupon coupon = fixed("20.00");

            assertThat(coupon.calculateDiscount(new BigDecimal("135.00"))).isEqualByComparingTo("20.00");
        }

        @Test
        @DisplayName("clamps a fixed discount to the subtotal, so a cart never goes negative")
        void fixedAmountClampedToSubtotal() {
            // The second clamp. A 50.00 coupon against a 30.00 cart discounts 30.00, not 50.00 —
            // otherwise the order total would be -20.00 and we would owe the customer money.
            Coupon coupon = fixed("50.00");

            assertThat(coupon.calculateDiscount(new BigDecimal("30.00"))).isEqualByComparingTo("30.00");
        }

        @Test
        @DisplayName("ignores maxDiscountAmount for a fixed-amount coupon")
        void fixedAmountIgnoresCap() {
            Coupon coupon = fixed("20.00");
            coupon.setMaxDiscountAmount(new BigDecimal("5.00"));

            assertThat(coupon.calculateDiscount(new BigDecimal("100.00"))).isEqualByComparingTo("20.00");
        }

        @Test
        @DisplayName("discounts nothing against an empty subtotal")
        void zeroSubtotal() {
            assertThat(fixed("20.00").calculateDiscount(BigDecimal.ZERO)).isEqualByComparingTo("0.00");
            assertThat(percentage("10.00", null).calculateDiscount(BigDecimal.ZERO)).isEqualByComparingTo("0.00");
        }
    }

    @Nested
    @DisplayName("eligibility")
    class Eligibility {

        @Test
        @DisplayName("validFrom is inclusive and validUntil is exclusive")
        void validityWindowBoundaries() {
            Coupon coupon = percentage("10.00", null);
            coupon.setValidFrom(NOW);
            coupon.setValidUntil(NOW.plus(Duration.ofDays(1)));

            assertThat(coupon.isWithinValidityWindow(NOW)).isTrue();
            assertThat(coupon.isNotYetActiveAt(NOW)).isFalse();

            // The instant validUntil arrives, the coupon is expired.
            Instant expiry = NOW.plus(Duration.ofDays(1));
            assertThat(coupon.isExpiredAt(expiry)).isTrue();
            assertThat(coupon.isWithinValidityWindow(expiry)).isFalse();

            assertThat(coupon.isNotYetActiveAt(NOW.minusSeconds(1))).isTrue();
        }

        @Test
        @DisplayName("minimum purchase is met at exactly the threshold")
        void minimumPurchaseIsInclusive() {
            Coupon coupon = fixed("20.00");
            coupon.setMinPurchaseAmount(new BigDecimal("100.00"));

            assertThat(coupon.meetsMinimumPurchase(new BigDecimal("100.00"))).isTrue();
            assertThat(coupon.meetsMinimumPurchase(new BigDecimal("99.99"))).isFalse();
            // Scale must not matter: 100.0 and 100.00 are the same amount.
            assertThat(coupon.meetsMinimumPurchase(new BigDecimal("100.0"))).isTrue();
        }

        @Test
        @DisplayName("a null usage limit means unlimited redemptions")
        void nullUsageLimitIsUnlimited() {
            Coupon coupon = fixed("20.00");
            coupon.setUsageLimit(null);
            coupon.setTimesUsed(10_000);

            assertThat(coupon.hasRemainingUsage()).isTrue();
        }

        @Test
        @DisplayName("usage is exhausted once timesUsed reaches the limit")
        void usageLimitExhausted() {
            Coupon coupon = fixed("20.00");
            coupon.setUsageLimit(2);

            coupon.setTimesUsed(1);
            assertThat(coupon.hasRemainingUsage()).isTrue();

            coupon.setTimesUsed(2);
            assertThat(coupon.hasRemainingUsage()).isFalse();
        }
    }

    @Nested
    @DisplayName("redemption accounting")
    class Redemption {

        @Test
        @DisplayName("redeem consumes one use, refund gives it back")
        void redeemAndRefundAreSymmetric() {
            Coupon coupon = fixed("20.00");
            coupon.setUsageLimit(5);

            coupon.redeem();
            assertThat(coupon.getTimesUsed()).isEqualTo(1);

            coupon.refundRedemption();
            assertThat(coupon.getTimesUsed()).isZero();
        }

        @Test
        @DisplayName("redeeming an exhausted coupon throws rather than overdrawing it")
        void redeemBeyondLimitThrows() {
            Coupon coupon = fixed("20.00");
            coupon.setUsageLimit(1);
            coupon.redeem();

            assertThatThrownBy(coupon::redeem)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("no remaining usage");
        }

        @Test
        @DisplayName("refunding an unused coupon never drives timesUsed negative")
        void refundNeverGoesNegative() {
            Coupon coupon = fixed("20.00");

            coupon.refundRedemption();

            assertThat(coupon.getTimesUsed()).isZero();
        }
    }

    private static Coupon percentage(String value, String cap) {
        return baseCoupon()
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal(value))
                .maxDiscountAmount(cap == null ? null : new BigDecimal(cap))
                .build();
    }

    private static Coupon fixed(String value) {
        return baseCoupon()
                .discountType(DiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal(value))
                .build();
    }

    private static Coupon.CouponBuilder baseCoupon() {
        return Coupon.builder()
                .code("TEST")
                .minPurchaseAmount(BigDecimal.ZERO)
                .validFrom(NOW.minus(Duration.ofDays(1)))
                .validUntil(NOW.plus(Duration.ofDays(1)))
                .timesUsed(0)
                .active(true);
    }
}
