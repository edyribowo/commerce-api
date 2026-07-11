package com.playground.commerce.service.order;

import com.playground.commerce.common.dto.PageResponse;
import com.playground.commerce.common.exception.BusinessRuleException;
import com.playground.commerce.common.exception.ForbiddenException;
import com.playground.commerce.common.exception.ResourceNotFoundException;
import com.playground.commerce.common.util.MoneyUtils;
import com.playground.commerce.dto.order.OrderResponse;
import com.playground.commerce.entity.cart.Cart;
import com.playground.commerce.entity.cart.CartItem;
import com.playground.commerce.entity.order.Order;
import com.playground.commerce.entity.order.OrderItem;
import com.playground.commerce.entity.order.OrderStatus;
import com.playground.commerce.entity.user.User;
import com.playground.commerce.mapper.order.OrderMapper;
import com.playground.commerce.repository.order.OrderRepository;
import com.playground.commerce.service.coupon.AppliedCoupon;
import com.playground.commerce.service.coupon.CouponService;
import com.playground.commerce.service.product.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;

/**
 * The order lifecycle.
 *
 * <h2>Domain: Order</h2>
 * Depends on Product inventory (to return units when an order is cancelled) and on Coupon (to
 * refund a redemption). Depended upon by Checkout (which creates orders) and Payment (which
 * completes them).
 *
 * <h2>The cancellation asymmetry</h2>
 * Cancelling is not one operation but two, chosen by the order's state:
 * <ul>
 *   <li>{@code PENDING_PAYMENT} → the units were only <em>reserved</em>. Release the reservation;
 *       on-hand stock never moved.</li>
 *   <li>{@code PAID} → the units were <em>sold</em>, and the coupon redeemed. Restock them, and
 *       hand the redemption back.</li>
 * </ul>
 * Getting this backwards silently corrupts inventory rather than throwing, which is what makes it
 * a genuinely valuable thing for a regression suite to cover.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final InventoryService inventoryService;
    private final CouponService couponService;
    private final OrderNumberGenerator orderNumberGenerator;
    private final OrderMapper orderMapper;
    private final Clock clock;

    /** The caller's order history, newest first. */
    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> listForUser(Long userId, Pageable pageable) {
        return PageResponse.from(
                orderRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable), orderMapper::toResponse);
    }

    /** @throws ForbiddenException if the order exists but belongs to someone else */
    @Transactional(readOnly = true)
    public OrderResponse getForUser(Long userId, Long orderId) {
        return orderMapper.toResponse(requireOwnedOrder(userId, orderId));
    }

    /**
     * Builds a {@code PENDING_PAYMENT} order from a cart.
     *
     * <p>Called only by Checkout, which is responsible for reserving inventory in the same
     * transaction. This method deliberately does <em>not</em> touch inventory: an order that
     * exists without a reservation is a bug Checkout must not be able to introduce by forgetting
     * a call, so the two live side by side in one visible place.
     *
     * <p>Line prices are copied from the cart's snapshots, not re-read from the catalogue.
     *
     * @param appliedCoupon a pre-validated coupon, or {@code null} for no discount
     */
    @Transactional
    public Order createPendingOrder(User user, Cart cart, AppliedCoupon appliedCoupon, String shippingAddress) {
        BigDecimal subtotal = cart.getSubtotal();
        BigDecimal discount = appliedCoupon == null ? MoneyUtils.ZERO : MoneyUtils.normalize(appliedCoupon.discountAmount());
        BigDecimal total = MoneyUtils.atLeastZero(subtotal.subtract(discount));

        Order order = Order.builder()
                .orderNumber(orderNumberGenerator.generate())
                .user(user)
                .status(OrderStatus.PENDING_PAYMENT)
                .subtotal(subtotal)
                .discountAmount(discount)
                .totalAmount(total)
                .couponCode(appliedCoupon == null ? null : appliedCoupon.code())
                .couponId(appliedCoupon == null ? null : appliedCoupon.couponId())
                .shippingAddress(shippingAddress.trim())
                .build();

        for (CartItem cartItem : cart.getItems()) {
            order.addItem(OrderItem.builder()
                    .product(cartItem.getProduct())
                    .productName(cartItem.getProduct().getName())
                    .productSku(cartItem.getProduct().getSku())
                    .quantity(cartItem.getQuantity())
                    .unitPrice(MoneyUtils.normalize(cartItem.getUnitPrice()))
                    .build());
        }

        Order saved = orderRepository.save(order);
        log.info("Created order {} for user {} totalling {}", saved.getOrderNumber(), user.getId(), total);
        return saved;
    }

    /**
     * Marks an order paid. Called by Payment once the gateway has authorised the charge.
     *
     * @throws IllegalStateException if the order is not {@code PENDING_PAYMENT}
     */
    @Transactional
    public void markPaid(Order order) {
        order.markPaid(clock.instant());
        log.info("Order {} marked paid", order.getOrderNumber());
    }

    /**
     * Cancels an order and undoes its side effects.
     *
     * <p>Idempotency is not claimed: cancelling an already-cancelled order is rejected rather than
     * ignored, because silently succeeding would hide a double-cancel bug that had already
     * restocked inventory twice.
     *
     * @throws ForbiddenException if the order belongs to another user
     * @throws BusinessRuleException if the order is already cancelled
     */
    @Transactional
    public OrderResponse cancel(Long userId, Long orderId, String reason) {
        Order order = requireOwnedOrder(userId, orderId);

        if (!order.getStatus().isCancellable()) {
            throw new BusinessRuleException(
                    "ORDER_NOT_CANCELLABLE",
                    "Order %s is %s and cannot be cancelled".formatted(order.getOrderNumber(), order.getStatus()));
        }

        // Capture the state before the transition: markCancelled overwrites it, and the correct
        // inventory operation depends on what the order *was*.
        boolean wasPaid = order.getStatus() == OrderStatus.PAID;

        if (wasPaid) {
            // The units were sold and the coupon consumed. Both must come back.
            inventoryService.restockForOrder(order);
            Optional.ofNullable(order.getCouponId()).ifPresent(couponService::refundRedemption);
        } else {
            // Only a reservation was ever held; no coupon was redeemed, so none is refunded.
            inventoryService.releaseForOrder(order);
        }

        order.markCancelled(clock.instant(), reason);
        log.info("Cancelled order {} (was paid: {})", order.getOrderNumber(), wasPaid);

        return orderMapper.toResponse(order);
    }

    /**
     * Loads an order the caller is allowed to pay for.
     *
     * @throws BusinessRuleException if the order is not awaiting payment
     */
    @Transactional(readOnly = true)
    public Order requirePayableOrder(Long userId, Long orderId) {
        Order order = requireOwnedOrder(userId, orderId);

        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new BusinessRuleException(
                    "ORDER_NOT_PAYABLE",
                    "Order %s is %s and cannot be paid".formatted(order.getOrderNumber(), order.getStatus()));
        }

        return order;
    }

    /**
     * Loads an order and asserts the caller owns it.
     *
     * <p>Returns {@code 403} rather than {@code 404} for someone else's order. The id came from
     * the caller's own order list or from a checkout response, so an unauthorised access here is a
     * genuine authorisation failure worth reporting distinctly — unlike the cart-item case, where
     * ids are guessable and {@code 404} avoids confirming existence.
     */
    @Transactional(readOnly = true)
    public Order requireOwnedOrder(Long userId, Long orderId) {
        Order order = orderRepository.findById(orderId).orElseThrow(() -> ResourceNotFoundException.of("Order", orderId));

        if (!order.isOwnedBy(userId)) {
            throw new ForbiddenException("ORDER_ACCESS_DENIED", "This order belongs to another user");
        }

        return order;
    }
}
