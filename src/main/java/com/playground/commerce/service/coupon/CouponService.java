package com.playground.commerce.service.coupon;

import com.playground.commerce.common.exception.BusinessRuleException;
import com.playground.commerce.common.exception.ResourceNotFoundException;
import com.playground.commerce.dto.coupon.CouponApplicationResponse;
import com.playground.commerce.entity.cart.Cart;
import com.playground.commerce.entity.coupon.Coupon;
import com.playground.commerce.mapper.coupon.CouponMapper;
import com.playground.commerce.repository.coupon.CouponRepository;
import com.playground.commerce.service.cart.CartService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;

/**
 * Coupon validation, pricing, and redemption accounting.
 *
 * <h2>Domain: Coupon</h2>
 * Depends on Cart (to price a preview). Depended upon by Checkout (which validates a coupon before
 * creating an order) and Payment (which redeems it once the charge clears). A change to the
 * discount arithmetic here therefore changes the order totals Checkout writes and the amount
 * Payment charges — the canonical worked example of why test impact analysis needs a call graph
 * rather than a filename match.
 *
 * <h2>When a redemption is consumed</h2>
 * Not at preview, and not at checkout — only when a payment succeeds. Previewing or abandoning a
 * checkout must not burn a limited-use coupon. Cancelling a paid order refunds the redemption.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponService {

    private final CouponRepository couponRepository;
    private final CartService cartService;
    private final CouponMapper couponMapper;
    private final Clock clock;

    /**
     * Previews a coupon against the caller's current cart. Consumes nothing and persists nothing.
     *
     * <p>A successful preview is <em>not</em> a promise: the cart or the coupon may change before
     * checkout re-validates. Clients must handle a preview that later fails.
     *
     * @throws BusinessRuleException if the cart is empty or the coupon is ineligible
     */
    @Transactional(readOnly = true)
    public CouponApplicationResponse previewForCart(Long userId, String code) {
        Cart cart = cartService.getOrCreateActiveCart(userId);

        if (cart.isEmpty()) {
            throw new BusinessRuleException("CART_EMPTY", "Add items to your cart before applying a coupon");
        }

        BigDecimal subtotal = cart.getSubtotal();
        Coupon coupon = validateForSubtotal(code, subtotal);

        return couponMapper.toApplicationResponse(coupon, subtotal, coupon.calculateDiscount(subtotal));
    }

    /**
     * Runs every eligibility rule against a subtotal and returns the coupon if all pass.
     *
     * <p>The order of the checks is a product decision, not an accident. A coupon that is both
     * expired and below its minimum purchase reports {@code COUPON_EXPIRED}, because that is the
     * problem the shopper cannot fix by adding items. Reordering these checks changes which error
     * code clients see and will break tests — as it should.
     *
     * @throws ResourceNotFoundException if no coupon has this code
     * @throws BusinessRuleException if the coupon exists but cannot be used
     */
    @Transactional(readOnly = true)
    public Coupon validateForSubtotal(String code, BigDecimal subtotal) {
        Coupon coupon = couponRepository
                .findByCodeIgnoreCase(code.trim())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "COUPON_NOT_FOUND", "No coupon exists with code '%s'".formatted(code)));

        Instant now = clock.instant();

        if (!coupon.isActive()) {
            throw new BusinessRuleException(
                    "COUPON_INACTIVE", "Coupon '%s' is no longer active".formatted(coupon.getCode()));
        }
        if (coupon.isNotYetActiveAt(now)) {
            throw new BusinessRuleException(
                    "COUPON_NOT_YET_ACTIVE", "Coupon '%s' cannot be used yet".formatted(coupon.getCode()));
        }
        if (coupon.isExpiredAt(now)) {
            throw new BusinessRuleException(
                    "COUPON_EXPIRED", "Coupon '%s' expired on %s".formatted(coupon.getCode(), coupon.getValidUntil()));
        }
        if (!coupon.hasRemainingUsage()) {
            throw new BusinessRuleException(
                    "COUPON_USAGE_LIMIT_REACHED",
                    "Coupon '%s' has reached its usage limit".formatted(coupon.getCode()));
        }
        if (!coupon.meetsMinimumPurchase(subtotal)) {
            throw new BusinessRuleException(
                    "COUPON_MINIMUM_PURCHASE_NOT_MET",
                    "Coupon '%s' requires a minimum purchase of %s, cart subtotal is %s"
                            .formatted(coupon.getCode(), coupon.getMinPurchaseAmount(), subtotal));
        }

        return coupon;
    }

    /**
     * Validates a coupon and reduces it to the value Checkout needs.
     *
     * @throws ResourceNotFoundException if no coupon has this code
     * @throws BusinessRuleException if the coupon cannot be applied to this subtotal
     */
    @Transactional(readOnly = true)
    public AppliedCoupon applyToSubtotal(String code, BigDecimal subtotal) {
        Coupon coupon = validateForSubtotal(code, subtotal);
        return new AppliedCoupon(coupon.getId(), coupon.getCode(), coupon.calculateDiscount(subtotal));
    }

    /**
     * Consumes one redemption. Called by Payment, and only after the charge has cleared.
     *
     * <p>The usage limit is re-checked here rather than trusted from checkout time: a limited-use
     * coupon may have been exhausted by someone else in between. The {@code @Version} column on
     * {@link Coupon} turns two simultaneous redemptions of the last use into an optimistic-lock
     * failure for one of them.
     *
     * @throws BusinessRuleException if the coupon was exhausted since checkout
     */
    @Transactional
    public void redeem(Long couponId) {
        Coupon coupon = requireCoupon(couponId);

        if (!coupon.hasRemainingUsage()) {
            throw new BusinessRuleException(
                    "COUPON_USAGE_LIMIT_REACHED",
                    "Coupon '%s' was exhausted before this payment completed".formatted(coupon.getCode()));
        }

        coupon.redeem();
        log.info("Redeemed coupon {} ({} of {} used)", coupon.getCode(), coupon.getTimesUsed(), coupon.getUsageLimit());
    }

    /** Returns a redemption when a paid order is cancelled, so the shopper is not charged a use for nothing. */
    @Transactional
    public void refundRedemption(Long couponId) {
        Coupon coupon = requireCoupon(couponId);
        coupon.refundRedemption();
        log.info("Refunded a redemption of coupon {} ({} now used)", coupon.getCode(), coupon.getTimesUsed());
    }

    private Coupon requireCoupon(Long couponId) {
        return couponRepository
                .findById(couponId)
                .orElseThrow(() -> ResourceNotFoundException.of("Coupon", couponId));
    }
}
