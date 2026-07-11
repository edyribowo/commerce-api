package com.playground.commerce.controller.cart;

import com.playground.commerce.config.security.CurrentUser;
import com.playground.commerce.config.security.AuthenticatedUser;
import com.playground.commerce.config.security.RequireAuth;
import com.playground.commerce.dto.cart.AddCartItemRequest;
import com.playground.commerce.dto.cart.CartResponse;
import com.playground.commerce.service.cart.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The caller's shopping cart.
 *
 * <p>{@link RequireAuth} on the class covers every handler. There is no "cart id" in any path: a
 * caller can only ever address their own cart, which removes an entire class of authorisation bug.
 */
@Tag(name = "Cart", description = "Manage the authenticated caller's shopping cart")
@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
@RequireAuth
public class CartController {

    private final CartService cartService;

    /** Never {@code 404}: a caller without a cart is given a new empty one. */
    @Operation(
            summary = "Get the caller's cart",
            description = "Creates an empty cart on first access. `checkoutBlocked` tells you whether "
                    + "checkout would currently fail.")
    @GetMapping
    public ResponseEntity<CartResponse> getCart(@CurrentUser AuthenticatedUser user) {
        return ResponseEntity.ok(cartService.getCart(user.id()));
    }

    /**
     * {@code 201 Created}: a cart item resource now exists. Adding a product already in the cart
     * increases its quantity rather than creating a second line.
     */
    @Operation(
            summary = "Add an item to the cart",
            description = "Increments the quantity if the product is already present. "
                    + "Availability is checked against the resulting cumulative quantity, not the increment. "
                    + "Adding to a cart reserves no stock — reservation happens at checkout.")
    @PostMapping("/items")
    public ResponseEntity<CartResponse> addItem(
            @CurrentUser AuthenticatedUser user, @Valid @RequestBody AddCartItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cartService.addItem(user.id(), request));
    }

    /**
     * Removes an entire line regardless of quantity.
     *
     * <p>Returns the updated cart rather than {@code 204}, so a client does not need a follow-up
     * {@code GET} to refresh its subtotal.
     *
     * @param id the cart <em>item</em> id, not the product id
     */
    @Operation(
            summary = "Remove an item from the cart",
            description = "Takes the cart item id (not the product id) and removes the whole line. "
                    + "Returns the updated cart. Unknown ids return 404.")
    @DeleteMapping("/items/{id}")
    public ResponseEntity<CartResponse> removeItem(@CurrentUser AuthenticatedUser user, @PathVariable Long id) {
        return ResponseEntity.ok(cartService.removeItem(user.id(), id));
    }
}
