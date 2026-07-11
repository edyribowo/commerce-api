package com.playground.commerce.controller.coupon;

import com.playground.commerce.config.security.AuthenticatedUser;
import com.playground.commerce.config.security.CurrentUser;
import com.playground.commerce.config.security.RequireAuth;
import com.playground.commerce.dto.coupon.ApplyCouponRequest;
import com.playground.commerce.dto.coupon.CouponApplicationResponse;
import com.playground.commerce.service.coupon.CouponService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Coupon preview against the caller's cart. */
@Tag(name = "Coupon", description = "Evaluate a coupon against the caller's cart")
@RestController
@RequestMapping("/api/coupons")
@RequiredArgsConstructor
@RequireAuth
public class CouponController {

    private final CouponService couponService;

    /**
     * {@code 200 OK} and a {@code POST}: this reads rather than writes, but the coupon code belongs
     * in a body rather than a URL, and the operation is not addressable as a resource. Nothing is
     * persisted and no redemption is consumed.
     *
     * <p>A successful preview is not a guarantee. Checkout re-validates the coupon against the cart
     * as it stands at that moment, and may still reject it.
     */
    @Operation(
            summary = "Preview a coupon against the cart",
            description = "Returns the discount the coupon would give on the caller's current cart. "
                    + "Consumes no redemption and persists nothing. Checkout re-validates independently, "
                    + "so a successful preview can still fail later. "
                    + "Rejections return 422 with a specific code such as COUPON_EXPIRED or "
                    + "COUPON_MINIMUM_PURCHASE_NOT_MET.")
    @PostMapping("/apply")
    public ResponseEntity<CouponApplicationResponse> apply(
            @CurrentUser AuthenticatedUser user, @Valid @RequestBody ApplyCouponRequest request) {
        return ResponseEntity.ok(couponService.previewForCart(user.id(), request.code()));
    }
}
