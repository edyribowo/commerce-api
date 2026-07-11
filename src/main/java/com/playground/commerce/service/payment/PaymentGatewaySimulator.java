package com.playground.commerce.service.payment;

import com.playground.commerce.common.exception.PaymentGatewayException;
import com.playground.commerce.entity.payment.PaymentMethod;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

/**
 * A stand-in for a real card processor.
 *
 * <h2>Why it is deterministic</h2>
 * The outcome is a pure function of the card number and amount — there is no randomness and no
 * network call. A test that wants a decline asks for one by number; it never has to mock this
 * class, retry, or tolerate flake. Randomised failure would make every downstream suite
 * intermittently red, which is the opposite of what a regression-selection playground needs.
 *
 * <h2>Test cards</h2>
 * All are Luhn-valid, so they pass {@code PaymentService}'s format check and reach the gateway.
 * The numbers mirror the convention Stripe uses, which makes them memorable.
 *
 * <table border="1">
 *   <caption>Card number to outcome</caption>
 *   <tr><th>Number</th><th>Outcome</th></tr>
 *   <tr><td>{@code 4242424242424242}</td><td>Succeeds (any other Luhn-valid number also succeeds)</td></tr>
 *   <tr><td>{@code 4000000000000002}</td><td>Declined — issuer refused</td></tr>
 *   <tr><td>{@code 4000000000009995}</td><td>Declined — insufficient funds</td></tr>
 *   <tr><td>{@code 4000000000000119}</td><td>Gateway timeout — {@code 502}, no payment recorded</td></tr>
 * </table>
 *
 * <p>Non-card methods bypass the card rules: {@code BANK_TRANSFER} always succeeds, and
 * {@code WALLET} declines above {@link #WALLET_LIMIT} so there is a decline path that does not
 * involve a card at all.
 */
@Slf4j
@Component
public class PaymentGatewaySimulator {

    private static final String CARD_TIMEOUT = "4000000000000119";

    /** Card numbers that produce a decline, mapped to the reason the "issuer" gives. */
    private static final Map<String, String> DECLINE_REASONS = Map.of(
            "4000000000000002", "Card declined by issuer",
            "4000000000009995", "Insufficient funds");

    /** Kept for documentation and for tests that want to enumerate the special cases. */
    public static final Set<String> SPECIAL_CARDS =
            Set.of(CARD_TIMEOUT, "4000000000000002", "4000000000009995");

    /** Wallet payments above this amount are declined. */
    public static final BigDecimal WALLET_LIMIT = new BigDecimal("5000.00");

    /**
     * Attempts a charge.
     *
     * @param cardNumber the full card number, or {@code null} for non-card methods
     * @return the gateway's answer — authorised, or declined with a reason
     * @throws PaymentGatewayException when the gateway does not answer at all. This is <em>not</em>
     *     a decline: nothing is recorded and the caller must surface {@code 502} so the charge can
     *     be safely retried.
     */
    public GatewayResult charge(PaymentMethod method, String cardNumber, BigDecimal amount) {
        if (!method.requiresCardDetails()) {
            return chargeWithoutCard(method, amount);
        }

        if (CARD_TIMEOUT.equals(cardNumber)) {
            log.warn("Simulated gateway timeout for a charge of {}", amount);
            throw new PaymentGatewayException(
                    "PAYMENT_GATEWAY_TIMEOUT", "The payment gateway did not respond; no charge was made");
        }

        String declineReason = DECLINE_REASONS.get(cardNumber);
        if (declineReason != null) {
            log.info("Simulated decline: {}", declineReason);
            return GatewayResult.decline(declineReason);
        }

        return GatewayResult.approve();
    }

    private GatewayResult chargeWithoutCard(PaymentMethod method, BigDecimal amount) {
        if (method == PaymentMethod.WALLET && amount.compareTo(WALLET_LIMIT) > 0) {
            return GatewayResult.decline("Wallet balance cannot cover a charge above %s".formatted(WALLET_LIMIT));
        }
        return GatewayResult.approve();
    }

    /**
     * The gateway's answer.
     *
     * @param authorised whether the charge went through
     * @param failureReason the issuer's stated reason; {@code null} when authorised
     */
    public record GatewayResult(boolean authorised, String failureReason) {

        static GatewayResult approve() {
            return new GatewayResult(true, null);
        }

        static GatewayResult decline(String reason) {
            return new GatewayResult(false, reason);
        }
    }
}
