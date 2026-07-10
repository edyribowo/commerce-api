package com.playground.commerce.controller.order;

import com.playground.commerce.common.dto.PageResponse;
import com.playground.commerce.config.security.AuthenticatedUser;
import com.playground.commerce.config.security.CurrentUser;
import com.playground.commerce.config.security.RequireAuth;
import com.playground.commerce.dto.order.OrderResponse;
import com.playground.commerce.service.order.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The caller's order history and cancellation. */
@Tag(name = "Order", description = "View and cancel the caller's orders")
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
@RequireAuth
public class OrderController {

    private final OrderService orderService;

    @Operation(summary = "List the caller's orders", description = "Paged, newest first.")
    @GetMapping
    public ResponseEntity<PageResponse<OrderResponse>> list(
            @CurrentUser AuthenticatedUser user, @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(orderService.listForUser(user.id(), pageable));
    }

    /** Another user's order id yields {@code 403}, not {@code 404} — the id is not guessable, so the distinction is safe. */
    @Operation(
            summary = "Fetch one order",
            description = "Returns 403 ORDER_ACCESS_DENIED if the order belongs to someone else.")
    @GetMapping("/{id}")
    public ResponseEntity<OrderResponse> getById(@CurrentUser AuthenticatedUser user, @PathVariable Long id) {
        return ResponseEntity.ok(orderService.getForUser(user.id(), id));
    }

    /**
     * Cancels an order.
     *
     * <p>Returns {@code 200} with the cancelled order rather than {@code 204}. The order is not
     * deleted — it moves to {@code CANCELLED} — and the response carries the timestamps and reason
     * a client would otherwise have to re-fetch. A bare {@code 204} would misrepresent a
     * state transition as a removal.
     *
     * <p>The inventory consequence depends on the prior state: an unpaid order releases its
     * reservation, while a paid one restocks the units and refunds the coupon redemption.
     */
    @Operation(
            summary = "Cancel an order",
            description = "Moves the order to CANCELLED and undoes its side effects. "
                    + "PENDING_PAYMENT releases the inventory reservation; PAID restocks the units and "
                    + "refunds any coupon redemption. Returns the cancelled order. "
                    + "An already-cancelled order returns 422 ORDER_NOT_CANCELLABLE rather than "
                    + "silently succeeding.")
    @DeleteMapping("/{id}")
    public ResponseEntity<OrderResponse> cancel(
            @CurrentUser AuthenticatedUser user,
            @PathVariable Long id,
            @RequestParam(required = false, defaultValue = "Cancelled by customer") String reason) {
        return ResponseEntity.ok(orderService.cancel(user.id(), id, reason));
    }
}
