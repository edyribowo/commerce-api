package com.playground.commerce.controller.payment;

import com.playground.commerce.config.security.AuthenticatedUser;
import com.playground.commerce.config.security.CurrentUser;
import com.playground.commerce.config.security.RequireAuth;
import com.playground.commerce.dto.payment.PaymentRequest;
import com.playground.commerce.dto.payment.PaymentResponse;
import com.playground.commerce.service.payment.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Charges a pending order through the simulated gateway. */
@Tag(name = "Payment", description = "Pay for a pending order")
@RestController
@RequestMapping("/api/payment")
@RequiredArgsConstructor
@RequireAuth
public class PaymentController {

    private final PaymentService paymentService;

    /**
     * {@code 200 OK} for <em>both</em> an authorised charge and a decline — check the {@code status}
     * field, not the HTTP code. A decline is a business outcome that was processed successfully and
     * recorded durably.
     *
     * <p>Only a gateway timeout produces an error status ({@code 502}), because in that case nothing
     * was recorded and the request may be safely retried.
     *
     * <p>The amount is taken from the order, never from the client.
     */
    @Operation(
            summary = "Pay for an order",
            description = """
                    Charges the order's stored total. Returns 200 for both outcomes — branch on `status`:

                    - `SUCCEEDED`: order becomes PAID, inventory reservation is committed, coupon redeemed.
                    - `DECLINED`: order stays PENDING_PAYMENT, inventory stays reserved, retry is allowed.

                    A gateway timeout returns 502 and records nothing.

                    Deterministic test cards (all Luhn-valid):
                    - `4242424242424242` succeeds
                    - `4000000000000002` declined by issuer
                    - `4000000000009995` insufficient funds
                    - `4000000000000119` gateway timeout (502)
                    """)
    @PostMapping
    public ResponseEntity<PaymentResponse> pay(
            @CurrentUser AuthenticatedUser user, @Valid @RequestBody PaymentRequest request) {
        return ResponseEntity.ok(paymentService.pay(user.id(), request));
    }

    /** The append-only attempt history for one order, declines included. */
    @Operation(
            summary = "List payment attempts for an order",
            description = "Every attempt, oldest first, including declines. Useful for root-cause analysis.")
    @GetMapping("/order/{orderId}")
    public ResponseEntity<List<PaymentResponse>> history(
            @CurrentUser AuthenticatedUser user, @PathVariable Long orderId) {
        return ResponseEntity.ok(paymentService.historyForOrder(user.id(), orderId));
    }
}
