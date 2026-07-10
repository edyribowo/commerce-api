package com.playground.commerce.entity.order;

import java.util.Set;

/**
 * The order lifecycle, expressed as an explicit state machine.
 *
 * <pre>
 *   PENDING_PAYMENT ──pay──▶ PAID ──cancel──▶ CANCELLED
 *          │                                      ▲
 *          └──────────────cancel──────────────────┘
 * </pre>
 *
 * <p>Declaring the legal transitions here — rather than scattering {@code if (status == …)}
 * checks across PaymentService and OrderService — means every domain agrees on what is legal,
 * and the full set of illegal transitions can be enumerated by a test.
 *
 * <p>Note the inventory consequence differs by source state: cancelling a
 * {@code PENDING_PAYMENT} order <em>releases</em> a reservation, whereas cancelling a
 * {@code PAID} order <em>restocks</em> units that were already sold.
 */
public enum OrderStatus {

    /** Created by checkout. Inventory is reserved but not yet sold. */
    PENDING_PAYMENT,

    /** Payment succeeded. Reservations have been committed and the coupon redeemed. */
    PAID,

    /** Terminal. Inventory has been returned and any coupon redemption refunded. */
    CANCELLED;

    static {
        PENDING_PAYMENT.allowedNext = Set.of(PAID, CANCELLED);
        PAID.allowedNext = Set.of(CANCELLED);
        CANCELLED.allowedNext = Set.of();
    }

    private Set<OrderStatus> allowedNext;

    public boolean canTransitionTo(OrderStatus target) {
        return allowedNext.contains(target);
    }

    /** No transition may leave a terminal state. */
    public boolean isTerminal() {
        return allowedNext.isEmpty();
    }

    public boolean isCancellable() {
        return canTransitionTo(CANCELLED);
    }
}
