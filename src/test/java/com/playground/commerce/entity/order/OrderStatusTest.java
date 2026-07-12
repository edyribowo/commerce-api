package com.playground.commerce.entity.order;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The order state machine.
 *
 * <p>Because the legal transitions are declared in one enum, the illegal ones can be enumerated
 * exhaustively rather than sampled. This test asserts the complement of the allowed set, so adding
 * a new status without deciding its transitions makes it fail.
 */
@DisplayName("OrderStatus")
class OrderStatusTest {

    @Test
    @DisplayName("a pending order may be paid or cancelled")
    void pendingTransitions() {
        assertThat(OrderStatus.PENDING_PAYMENT.canTransitionTo(OrderStatus.PAID)).isFalse();
        assertThat(OrderStatus.PENDING_PAYMENT.canTransitionTo(OrderStatus.CANCELLED)).isTrue();
    }

    @Test
    @DisplayName("a paid order may only be cancelled, never re-paid")
    void paidTransitions() {
        assertThat(OrderStatus.PAID.canTransitionTo(OrderStatus.CANCELLED)).isTrue();
        // Guards against double-charging an order that already succeeded.
        assertThat(OrderStatus.PAID.canTransitionTo(OrderStatus.PAID)).isFalse();
        assertThat(OrderStatus.PAID.canTransitionTo(OrderStatus.PENDING_PAYMENT)).isFalse();
    }

    @Test
    @DisplayName("cancelled is terminal")
    void cancelledIsTerminal() {
        assertThat(OrderStatus.CANCELLED.isTerminal()).isTrue();
        assertThat(OrderStatus.CANCELLED.isCancellable()).isFalse();

        for (OrderStatus target : OrderStatus.values()) {
            assertThat(OrderStatus.CANCELLED.canTransitionTo(target)).isFalse();
        }
    }

    @Test
    @DisplayName("only pending and paid orders are cancellable")
    void cancellableStates() {
        assertThat(OrderStatus.PENDING_PAYMENT.isCancellable()).isTrue();
        assertThat(OrderStatus.PAID.isCancellable()).isTrue();
        assertThat(OrderStatus.CANCELLED.isCancellable()).isFalse();
    }

    /**
     * The exhaustive complement. Every pair not explicitly allowed must be rejected, so a new
     * enum constant cannot silently inherit permissive behaviour.
     */
    @Test
    @DisplayName("every transition outside the allowed set is rejected")
    void allOtherTransitionsAreRejected() {
        Set<String> allowed = Set.of(
                "PENDING_PAYMENT->PAID",
                "PENDING_PAYMENT->CANCELLED",
                "PAID->CANCELLED");

        for (OrderStatus from : OrderStatus.values()) {
            for (OrderStatus to : OrderStatus.values()) {
                boolean expected = allowed.contains(from + "->" + to);
                assertThat(from.canTransitionTo(to))
                        .as("%s -> %s", from, to)
                        .isEqualTo(expected);
            }
        }
    }
}
