package com.playground.commerce.dto.order;

import com.playground.commerce.entity.order.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A placed order.
 *
 * <p>The invariant {@code subtotal - discountAmount == totalAmount} holds for every response this
 * API emits, and is worth asserting in an API test.
 */
@Schema(description = "A placed order and its financial breakdown")
public record OrderResponse(
        Long id,
        String orderNumber,
        OrderStatus status,
        List<OrderItemResponse> items,
        @Schema(description = "Sum of all line totals, before discount")
        BigDecimal subtotal,
        @Schema(description = "Zero when no coupon was applied")
        BigDecimal discountAmount,
        @Schema(description = "Always subtotal - discountAmount")
        BigDecimal totalAmount,
        @Schema(description = "The coupon consumed by this order, if any")
        String couponCode,
        String shippingAddress,
        @Schema(description = "True while the order can still be cancelled")
        boolean cancellable,
        Instant paidAt,
        Instant cancelledAt,
        String cancellationReason,
        Instant createdAt) {}
