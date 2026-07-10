package com.playground.commerce.mapper.order;

import com.playground.commerce.common.util.MoneyUtils;
import com.playground.commerce.dto.order.OrderItemResponse;
import com.playground.commerce.dto.order.OrderResponse;
import com.playground.commerce.entity.order.Order;
import com.playground.commerce.entity.order.OrderItem;
import org.springframework.stereotype.Component;

@Component
public class OrderMapper {

    public OrderResponse toResponse(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getStatus(),
                order.getItems().stream().map(this::toItemResponse).toList(),
                MoneyUtils.normalize(order.getSubtotal()),
                MoneyUtils.normalize(order.getDiscountAmount()),
                MoneyUtils.normalize(order.getTotalAmount()),
                order.getCouponCode(),
                order.getShippingAddress(),
                order.getStatus().isCancellable(),
                order.getPaidAt(),
                order.getCancelledAt(),
                order.getCancellationReason(),
                order.getCreatedAt());
    }

    /**
     * Reads the snapshotted name and SKU from the order item itself rather than from the
     * associated product, so a renamed product does not rewrite purchase history.
     */
    public OrderItemResponse toItemResponse(OrderItem item) {
        return new OrderItemResponse(
                item.getId(),
                item.getProduct().getId(),
                item.getProductSku(),
                item.getProductName(),
                item.getQuantity(),
                MoneyUtils.normalize(item.getUnitPrice()),
                item.getLineTotal());
    }
}
