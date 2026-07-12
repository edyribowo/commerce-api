package com.playground.commerce.mapper.cart;

import com.playground.commerce.common.util.MoneyUtils;
import com.playground.commerce.dto.cart.CartItemResponse;
import com.playground.commerce.dto.cart.CartResponse;
import com.playground.commerce.entity.cart.Cart;
import com.playground.commerce.entity.cart.CartItem;
import com.playground.commerce.entity.product.Product;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Maps {@link Cart} aggregates to their client-facing response DTOs.
 *
 * <p>Stateless and safe to share as a singleton Spring bean.
 */
@Component
public class CartMapper {

    public CartResponse toResponse(Cart cart) {
        List<CartItemResponse> items =
                cart.getItems().stream().map(this::toItemResponse).toList();

        // A cart is blocked when it is empty, or when any single line cannot be fulfilled.
        // This is the same predicate CheckoutService applies, surfaced so the client can see
        // the failure before attempting a checkout that is certain to be rejected.
        boolean checkoutBlocked = cart.isEmpty() || items.stream().anyMatch(CartItemResponse::insufficientStock);

        return new CartResponse(
                cart.getId(),
                cart.getStatus(),
                items,
                cart.getTotalItemCount(),
                cart.getSubtotal(),
                checkoutBlocked);
    }

    public CartItemResponse toItemResponse(CartItem item) {
        Product product = item.getProduct();
        BigDecimal snapshotPrice = MoneyUtils.normalize(item.getUnitPrice());
        BigDecimal currentPrice = MoneyUtils.normalize(product.getPrice());

        return new CartItemResponse(
                item.getId(),
                product.getId(),
                product.getSku(),
                product.getName(),
                item.getQuantity(),
                snapshotPrice,
                item.getLineTotal(),
                currentPrice,
                // compareTo, not equals: 10.0 and 10.00 are the same price at different scales.
                snapshotPrice.compareTo(currentPrice) != 0,
                !product.isActive() || !product.hasAvailable(item.getQuantity()));
    }
}
