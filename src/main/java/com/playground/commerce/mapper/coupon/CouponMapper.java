package com.playground.commerce.mapper.coupon;

import com.playground.commerce.common.util.MoneyUtils;
import com.playground.commerce.dto.coupon.CouponApplicationResponse;
import com.playground.commerce.entity.coupon.Coupon;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Maps an applied {@link Coupon} and its computed discount to a client-facing response DTO.
 *
 * <p>Stateless and safe to share as a singleton Spring bean.
 */
@Component
public class CouponMapper {

    /**
     * @param subtotal the cart total the discount was computed against
     * @param discountAmount the already-clamped discount produced by {@link Coupon#calculateDiscount}
     */
    public CouponApplicationResponse toApplicationResponse(
            Coupon coupon, BigDecimal subtotal, BigDecimal discountAmount) {

        BigDecimal normalizedSubtotal = MoneyUtils.normalize(subtotal);
        BigDecimal normalizedDiscount = MoneyUtils.normalize(discountAmount);

        return new CouponApplicationResponse(
                coupon.getCode(),
                coupon.getDescription(),
                coupon.getDiscountType(),
                MoneyUtils.normalize(coupon.getDiscountValue()),
                normalizedSubtotal,
                normalizedDiscount,
                // atLeastZero is belt-and-braces: calculateDiscount already clamps to the subtotal.
                MoneyUtils.atLeastZero(normalizedSubtotal.subtract(normalizedDiscount)));
    }
}
