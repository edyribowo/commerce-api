package com.playground.commerce.entity.coupon;

import com.playground.commerce.common.util.MoneyUtils;
import com.playground.commerce.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A promotional discount.
 *
 * <p>The eligibility predicates and the discount arithmetic live on the entity so that
 * {@code CouponService} reads as a sequence of named rules rather than a wall of conditionals,
 * and so the arithmetic can be unit-tested without a database.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "coupons")
public class Coupon extends BaseEntity {

    /** Guards against two concurrent redemptions consuming the last remaining use. */
    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(length = 255)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "discount_type", nullable = false, length = 20)
    private DiscountType discountType;

    /** A percentage (0–100) or an absolute amount, per {@link #discountType}. */
    @Column(name = "discount_value", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountValue;

    /** The cart subtotal must reach this before the coupon may be applied. */
    @Column(name = "min_purchase_amount", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal minPurchaseAmount = BigDecimal.ZERO;

    /** Ceiling on a percentage discount. {@code null} means uncapped. Ignored for fixed-amount coupons. */
    @Column(name = "max_discount_amount", precision = 12, scale = 2)
    private BigDecimal maxDiscountAmount;

    @Column(name = "valid_from", nullable = false)
    private Instant validFrom;

    @Column(name = "valid_until", nullable = false)
    private Instant validUntil;

    /** Total redemptions allowed across all users. {@code null} means unlimited. */
    @Column(name = "usage_limit")
    private Integer usageLimit;

    @Column(name = "times_used", nullable = false)
    @Builder.Default
    private int timesUsed = 0;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    // ---------------------------------------------------------------------
    // Eligibility rules — each is independently assertable.
    // ---------------------------------------------------------------------

    /** {@code validFrom} is inclusive, {@code validUntil} exclusive. */
    public boolean isWithinValidityWindow(Instant now) {
        return !now.isBefore(validFrom) && now.isBefore(validUntil);
    }

    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(validUntil);
    }

    public boolean isNotYetActiveAt(Instant now) {
        return now.isBefore(validFrom);
    }

    public boolean meetsMinimumPurchase(BigDecimal subtotal) {
        return MoneyUtils.isGreaterThanOrEqual(subtotal, MoneyUtils.normalize(minPurchaseAmount));
    }

    public boolean hasRemainingUsage() {
        return usageLimit == null || timesUsed < usageLimit;
    }

    // ---------------------------------------------------------------------
    // Discount arithmetic
    // ---------------------------------------------------------------------

    /**
     * The discount this coupon yields against {@code subtotal}, assuming eligibility has
     * already been established.
     *
     * <p>The result is clamped twice, and both clamps matter:
     * <ol>
     *   <li>A percentage discount is capped at {@code maxDiscountAmount}, when one is set.</li>
     *   <li>Any discount is capped at the subtotal itself — a fixed-amount coupon worth more
     *       than the cart reduces the total to zero, never below it.</li>
     * </ol>
     */
    public BigDecimal calculateDiscount(BigDecimal subtotal) {
        BigDecimal normalizedSubtotal = MoneyUtils.normalize(subtotal);

        BigDecimal rawDiscount = switch (discountType) {
            case PERCENTAGE -> {
                BigDecimal percentageDiscount = MoneyUtils.percentageOf(normalizedSubtotal, discountValue);
                yield maxDiscountAmount == null
                        ? percentageDiscount
                        : MoneyUtils.min(percentageDiscount, MoneyUtils.normalize(maxDiscountAmount));
            }
            case FIXED_AMOUNT -> MoneyUtils.normalize(discountValue);
        };

        return MoneyUtils.min(rawDiscount, normalizedSubtotal);
    }

    /** Consumes one redemption. Called only after a payment succeeds. */
    public void redeem() {
        if (!hasRemainingUsage()) {
            throw new IllegalStateException("Coupon %s has no remaining usage".formatted(code));
        }
        timesUsed++;
    }

    /** Returns a redemption when a paid order is cancelled, so the coupon is not silently burned. */
    public void refundRedemption() {
        if (timesUsed > 0) {
            timesUsed--;
        }
    }
}
