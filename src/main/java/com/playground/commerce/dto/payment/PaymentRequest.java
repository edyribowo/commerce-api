package com.playground.commerce.dto.payment;

import com.playground.commerce.entity.payment.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Pays for a pending order.
 *
 * <p>{@code cardNumber} is required only when {@code method} is {@code CREDIT_CARD}. That
 * conditional rule is enforced by {@code PaymentService} rather than a custom bean validator, so
 * it fails as a {@code 422} carrying a domain error code, consistent with the other payment rules.
 *
 * <p>The simulated gateway keys its outcome off the card number — see
 * {@code PaymentGatewaySimulator} for the numbers that force a decline or a timeout.
 */
@Schema(description = "Payment instruction for a pending order")
public record PaymentRequest(
        @Schema(example = "1")
        @NotNull(message = "Order id is required")
        Long orderId,

        @Schema(example = "CREDIT_CARD")
        @NotNull(message = "Payment method is required")
        PaymentMethod method,

        @Schema(
                example = "4242424242424242",
                description = "Digits only, 13-19 characters. Required for CREDIT_CARD; ignored otherwise.")
        @Pattern(regexp = "\\d{13,19}", message = "Card number must be 13 to 19 digits")
        String cardNumber) {

    public PaymentRequest {
        cardNumber = cardNumber == null || cardNumber.isBlank() ? null : cardNumber.trim();
    }

    public boolean hasCardNumber() {
        return cardNumber != null;
    }

    /** Last four digits, the only part of a card number this system is willing to retain. */
    public String cardLastFour() {
        return hasCardNumber() ? cardNumber.substring(cardNumber.length() - 4) : null;
    }
}
