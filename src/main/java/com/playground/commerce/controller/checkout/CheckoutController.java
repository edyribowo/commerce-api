package com.playground.commerce.controller.checkout;

import com.playground.commerce.config.security.AuthenticatedUser;
import com.playground.commerce.config.security.CurrentUser;
import com.playground.commerce.config.security.RequireAuth;
import com.playground.commerce.dto.checkout.CheckoutRequest;
import com.playground.commerce.dto.checkout.CheckoutResponse;
import com.playground.commerce.service.checkout.CheckoutService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Converts the caller's cart into an order awaiting payment. */
@Tag(name = "Checkout", description = "Turn the cart into a pending order")
@RestController
@RequestMapping("/api/checkout")
@RequiredArgsConstructor
@RequireAuth
public class CheckoutController {

    private final CheckoutService checkoutService;

    /**
     * {@code 201 Created}: an order resource now exists at {@code /api/orders/{id}}.
     *
     * <p>Stock is reserved but nothing is charged. The coupon, if any, is validated but not yet
     * redeemed — that happens when payment clears.
     */
    @Operation(
            summary = "Check out the cart",
            description = "Validates the cart, applies an optional coupon, reserves inventory, and creates a "
                    + "PENDING_PAYMENT order. The cart is then consumed and the next GET /api/cart returns "
                    + "a fresh empty one. Nothing is charged and no coupon redemption is spent here. "
                    + "Returns 422 CART_EMPTY on an empty cart and 409 INSUFFICIENT_STOCK if a line "
                    + "can no longer be fulfilled.")
    @PostMapping
    public ResponseEntity<CheckoutResponse> checkout(
            @CurrentUser AuthenticatedUser user, @Valid @RequestBody CheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(checkoutService.checkout(user.id(), request));
    }
}
