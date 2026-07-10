package com.playground.commerce.dto.checkout;

import com.playground.commerce.dto.order.OrderResponse;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The outcome of a successful checkout.
 *
 * <p>Wrapping the order rather than returning it bare leaves room to add checkout-specific
 * annotations (reserved-until timestamps, split shipments) without changing the order contract.
 */
@Schema(description = "The pending order produced by checkout, plus what to do next")
public record CheckoutResponse(
        OrderResponse order,
        @Schema(description = "Inventory is now reserved for this order and will be released if it is cancelled")
        boolean inventoryReserved,
        @Schema(example = "POST /api/payment with this order's id to complete the purchase")
        String nextStep) {

    public static CheckoutResponse of(OrderResponse order) {
        return new CheckoutResponse(
                order,
                true,
                "POST /api/payment with orderId=%d to complete the purchase".formatted(order.id()));
    }
}
