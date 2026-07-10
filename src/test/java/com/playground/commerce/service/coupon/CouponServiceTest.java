package com.playground.commerce.service.coupon;

import com.playground.commerce.common.exception.BusinessRuleException;
import com.playground.commerce.common.exception.ResourceNotFoundException;
import com.playground.commerce.entity.coupon.Coupon;
import com.playground.commerce.entity.coupon.DiscountType;
import com.playground.commerce.mapper.coupon.CouponMapper;
import com.playground.commerce.repository.coupon.CouponRepository;
import com.playground.commerce.service.cart.CartService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Coupon validation rules.
 *
 * <p>The {@link Clock} is fixed, so "expired" is a property of the data rather than of when the
 * suite happens to run. Nothing here sleeps, and nothing depends on wall-clock time.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CouponService")
class CouponServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-15T12:00:00Z");
    private static final BigDecimal SUBTOTAL = new BigDecimal("200.00");

    @Mock
    private CouponRepository couponRepository;

    @Mock
    private CartService cartService;

    private CouponService couponService;

    @BeforeEach
    void setUp() {
        couponService = new CouponService(
                couponRepository, cartService, new CouponMapper(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("returns the coupon when every rule passes")
    void validCouponPasses() {
        when(couponRepository.findByCodeIgnoreCase("SAVE10")).thenReturn(Optional.of(validCoupon()));

        Coupon result = couponService.validateForSubtotal("SAVE10", SUBTOTAL);

        assertThat(result.getCode()).isEqualTo("SAVE10");
    }

    @Test
    @DisplayName("reduces a valid coupon to the id, code, and clamped discount Checkout needs")
    void applyToSubtotalReturnsClampedDiscount() {
        Coupon coupon = validCoupon();
        coupon.setId(7L);
        coupon.setMaxDiscountAmount(new BigDecimal("15.00"));
        when(couponRepository.findByCodeIgnoreCase(anyString())).thenReturn(Optional.of(coupon));

        AppliedCoupon applied = couponService.applyToSubtotal("SAVE10", SUBTOTAL);

        assertThat(applied.couponId()).isEqualTo(7L);
        assertThat(applied.code()).isEqualTo("SAVE10");
        // 10% of 200.00 is 20.00, capped at 15.00.
        assertThat(applied.discountAmount()).isEqualByComparingTo("15.00");
    }

    @Test
    @DisplayName("an unknown code is a 404, not a rule violation")
    void unknownCodeThrowsNotFound() {
        when(couponRepository.findByCodeIgnoreCase("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> couponService.validateForSubtotal("NOPE", SUBTOTAL))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasFieldOrPropertyWithValue("errorCode", "COUPON_NOT_FOUND");
    }

    @Test
    @DisplayName("rejects a deactivated coupon")
    void inactiveCouponRejected() {
        Coupon coupon = validCoupon();
        coupon.setActive(false);
        when(couponRepository.findByCodeIgnoreCase(anyString())).thenReturn(Optional.of(coupon));

        assertThatThrownBy(() -> couponService.validateForSubtotal("SAVE10", SUBTOTAL))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("errorCode", "COUPON_INACTIVE");
    }

    @Test
    @DisplayName("rejects a coupon whose window has not opened")
    void notYetActiveCouponRejected() {
        Coupon coupon = validCoupon();
        coupon.setValidFrom(NOW.plus(Duration.ofDays(1)));
        coupon.setValidUntil(NOW.plus(Duration.ofDays(2)));
        when(couponRepository.findByCodeIgnoreCase(anyString())).thenReturn(Optional.of(coupon));

        assertThatThrownBy(() -> couponService.validateForSubtotal("SAVE10", SUBTOTAL))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("errorCode", "COUPON_NOT_YET_ACTIVE");
    }

    @Test
    @DisplayName("rejects an expired coupon")
    void expiredCouponRejected() {
        Coupon coupon = validCoupon();
        coupon.setValidUntil(NOW.minus(Duration.ofSeconds(1)));
        when(couponRepository.findByCodeIgnoreCase(anyString())).thenReturn(Optional.of(coupon));

        assertThatThrownBy(() -> couponService.validateForSubtotal("SAVE10", SUBTOTAL))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("errorCode", "COUPON_EXPIRED");
    }

    @Test
    @DisplayName("rejects a coupon that has hit its usage limit")
    void exhaustedCouponRejected() {
        Coupon coupon = validCoupon();
        coupon.setUsageLimit(5);
        coupon.setTimesUsed(5);
        when(couponRepository.findByCodeIgnoreCase(anyString())).thenReturn(Optional.of(coupon));

        assertThatThrownBy(() -> couponService.validateForSubtotal("SAVE10", SUBTOTAL))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("errorCode", "COUPON_USAGE_LIMIT_REACHED");
    }

    @Test
    @DisplayName("rejects a cart below the minimum purchase")
    void belowMinimumPurchaseRejected() {
        Coupon coupon = validCoupon();
        coupon.setMinPurchaseAmount(new BigDecimal("500.00"));
        when(couponRepository.findByCodeIgnoreCase(anyString())).thenReturn(Optional.of(coupon));

        assertThatThrownBy(() -> couponService.validateForSubtotal("SAVE10", SUBTOTAL))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("errorCode", "COUPON_MINIMUM_PURCHASE_NOT_MET");
    }

    /**
     * Pins the rule ordering. A coupon that is both expired and below its minimum reports
     * {@code COUPON_EXPIRED}, because that is the failure the shopper cannot fix by adding items.
     * Reordering the checks in {@code CouponService} will break this deliberately.
     */
    @Test
    @DisplayName("expiry is reported ahead of an unmet minimum purchase")
    void expiryTakesPrecedenceOverMinimumPurchase() {
        Coupon coupon = validCoupon();
        coupon.setValidUntil(NOW.minus(Duration.ofDays(1)));
        coupon.setMinPurchaseAmount(new BigDecimal("500.00"));
        when(couponRepository.findByCodeIgnoreCase(anyString())).thenReturn(Optional.of(coupon));

        assertThatThrownBy(() -> couponService.validateForSubtotal("SAVE10", SUBTOTAL))
                .hasFieldOrPropertyWithValue("errorCode", "COUPON_EXPIRED");
    }

    @Test
    @DisplayName("redeeming a coupon that was exhausted since checkout fails cleanly")
    void redeemExhaustedCouponThrows() {
        Coupon coupon = validCoupon();
        coupon.setId(7L);
        coupon.setUsageLimit(1);
        coupon.setTimesUsed(1);
        when(couponRepository.findById(7L)).thenReturn(Optional.of(coupon));

        assertThatThrownBy(() -> couponService.redeem(7L))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("errorCode", "COUPON_USAGE_LIMIT_REACHED");
    }

    @Test
    @DisplayName("redeem then refund leaves the usage count unchanged")
    void redeemThenRefundIsSymmetric() {
        Coupon coupon = validCoupon();
        coupon.setId(7L);
        coupon.setUsageLimit(10);
        when(couponRepository.findById(7L)).thenReturn(Optional.of(coupon));

        couponService.redeem(7L);
        assertThat(coupon.getTimesUsed()).isEqualTo(1);

        couponService.refundRedemption(7L);
        assertThat(coupon.getTimesUsed()).isZero();
    }

    private static Coupon validCoupon() {
        return Coupon.builder()
                .code("SAVE10")
                .description("10% off")
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("10.00"))
                .minPurchaseAmount(new BigDecimal("50.00"))
                .validFrom(NOW.minus(Duration.ofDays(1)))
                .validUntil(NOW.plus(Duration.ofDays(30)))
                .usageLimit(100)
                .timesUsed(0)
                .active(true)
                .build();
    }
}
