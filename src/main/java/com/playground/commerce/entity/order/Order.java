package com.playground.commerce.entity.order;

import com.playground.commerce.entity.BaseEntity;
import com.playground.commerce.entity.user.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A placed order.
 *
 * <p>Unlike {@link com.playground.commerce.entity.cart.Cart}, the monetary fields here <em>are</em>
 * stored rather than computed. An order is an immutable financial record; recomputing its total
 * from today's prices would be wrong. The stored {@code subtotal - discountAmount = totalAmount}
 * relationship is an invariant a test can assert directly.
 *
 * <p>{@code couponId} is retained alongside the human-readable {@code couponCode} so that
 * cancellation can refund the redemption against the exact coupon that was consumed, even if
 * the code were later reused.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "orders")
public class Order extends BaseEntity {

    /** Public-facing identifier, safe to expose and log. Format: {@code ORD-XXXXXXXX}. */
    @Column(name = "order_number", nullable = false, unique = true, length = 32)
    private String orderNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Builder.Default
    private OrderStatus status = OrderStatus.PENDING_PAYMENT;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Builder.Default
    private List<OrderItem> items = new ArrayList<>();

    /** Sum of the line totals, before any discount. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** Zero when no coupon was applied. */
    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal discountAmount = BigDecimal.ZERO;

    /** Always {@code subtotal - discountAmount}. */
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "coupon_code", length = 40)
    private String couponCode;

    @Column(name = "coupon_id")
    private Long couponId;

    @Column(name = "shipping_address", nullable = false, length = 500)
    private String shippingAddress;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 255)
    private String cancellationReason;

    public void addItem(OrderItem item) {
        item.setOrder(this);
        items.add(item);
    }

    public boolean hasCoupon() {
        return couponId != null;
    }

    public boolean isOwnedBy(Long userId) {
        return user.getId().equals(userId);
    }

    /**
     * Moves the order to {@code target}.
     *
     * @throws IllegalStateException when the transition is not permitted by {@link OrderStatus}
     */
    public void transitionTo(OrderStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new IllegalStateException(
                    "Order %s cannot move from %s to %s".formatted(orderNumber, status, target));
        }
        this.status = target;
    }

    /** Records a successful payment. */
    public void markPaid(Instant paidAt) {
        transitionTo(OrderStatus.PAID);
        this.paidAt = paidAt;
    }

    /** Records a cancellation. Callers are responsible for the inventory and coupon side effects. */
    public void markCancelled(Instant cancelledAt, String reason) {
        transitionTo(OrderStatus.CANCELLED);
        this.cancelledAt = cancelledAt;
        this.cancellationReason = reason;
    }

    /** True when cancelling this order must return sold units to stock rather than release a reservation. */
    public boolean wasPaidBeforeCancellation() {
        return paidAt != null;
    }
}
