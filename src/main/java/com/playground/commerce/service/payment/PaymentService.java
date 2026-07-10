package com.playground.commerce.service.payment;

import com.playground.commerce.common.exception.BusinessRuleException;
import com.playground.commerce.common.exception.ConflictException;
import com.playground.commerce.common.util.LuhnValidator;
import com.playground.commerce.dto.payment.PaymentRequest;
import com.playground.commerce.dto.payment.PaymentResponse;
import com.playground.commerce.entity.order.Order;
import com.playground.commerce.entity.payment.Payment;
import com.playground.commerce.entity.payment.PaymentStatus;
import com.playground.commerce.mapper.payment.PaymentMapper;
import com.playground.commerce.repository.payment.PaymentRepository;
import com.playground.commerce.service.coupon.CouponService;
import com.playground.commerce.service.order.OrderService;
import com.playground.commerce.service.payment.PaymentGatewaySimulator.GatewayResult;
import com.playground.commerce.service.product.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Charges an order and settles its consequences.
 *
 * <h2>Domain: Payment</h2>
 * <pre>
 *   Payment ─┬─▶ Order      (finds the payable order, then marks it paid)
 *            ├─▶ Inventory  (turns the reservation into a sale)
 *            └─▶ Coupon     (consumes the redemption)
 * </pre>
 * Payment is where a checkout's promises are made real. It is also where the coupon is finally
 * spent, which is why a change to {@code CouponService} must select payment tests as well as
 * coupon tests.
 *
 * <h2>Three outcomes, three shapes</h2>
 * <ol>
 *   <li><b>Authorised</b> → {@code 200}, order becomes {@code PAID}, inventory committed,
 *       coupon redeemed.</li>
 *   <li><b>Declined</b> → {@code 200} with {@code status=DECLINED}. The attempt is <em>recorded</em>,
 *       the order stays {@code PENDING_PAYMENT}, inventory stays reserved, and the shopper may
 *       retry with a different card. A decline is a business outcome, not an API failure.</li>
 *   <li><b>Gateway timeout</b> → {@code 502}, and the transaction rolls back. No payment row, no
 *       state change, nothing to reconcile. Safe to retry.</li>
 * </ol>
 * The difference between the second and third case is the whole reason {@code PaymentStatus} has
 * no {@code FAILED} member: a timeout produces no payment to give a status to.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final int REFERENCE_BYTES = 6;

    private final PaymentRepository paymentRepository;
    private final OrderService orderService;
    private final InventoryService inventoryService;
    private final CouponService couponService;
    private final PaymentGatewaySimulator gateway;
    private final PaymentMapper paymentMapper;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Pays for a pending order.
     *
     * <p>The order's stored {@code totalAmount} is charged. The client does not supply an amount,
     * and could not be trusted with one.
     *
     * @throws com.playground.commerce.common.exception.ForbiddenException if the order is not the caller's
     * @throws BusinessRuleException if the order is not payable, or card details are missing/invalid
     * @throws ConflictException if the order has already been paid
     * @throws com.playground.commerce.common.exception.PaymentGatewayException if the gateway does not respond
     */
    @Transactional
    public PaymentResponse pay(Long userId, PaymentRequest request) {
        Order order = orderService.requirePayableOrder(userId, request.orderId());

        // Defence in depth. requirePayableOrder already rejects a PAID order, so reaching this
        // means order.status and the payment history disagree — corruption, not a client error.
        if (paymentRepository.existsByOrderIdAndStatus(order.getId(), PaymentStatus.SUCCEEDED)) {
            throw new ConflictException(
                    "ORDER_ALREADY_PAID", "Order %s has already been paid".formatted(order.getOrderNumber()));
        }

        validateCardDetails(request);

        // Throws PaymentGatewayException on a timeout, rolling back before anything is written.
        GatewayResult result = gateway.charge(request.method(), request.cardNumber(), order.getTotalAmount());

        Payment payment = recordAttempt(order, request, result);

        if (result.authorised()) {
            settleSuccessfulPayment(order);
        } else {
            log.info("Payment declined for order {}: {}", order.getOrderNumber(), result.failureReason());
        }

        return paymentMapper.toResponse(payment);
    }

    /** The full attempt history for an order, declines included. */
    @Transactional(readOnly = true)
    public List<PaymentResponse> historyForOrder(Long userId, Long orderId) {
        Order order = orderService.requireOwnedOrder(userId, orderId);
        return paymentRepository.findByOrderIdOrderByProcessedAtAsc(order.getId()).stream()
                .map(paymentMapper::toResponse)
                .toList();
    }

    /**
     * Applies every consequence of a cleared charge, in an order chosen so a failure leaves nothing
     * half-done.
     *
     * <p>The coupon is redeemed <em>before</em> the order is marked paid. If the coupon was
     * exhausted since checkout, {@code redeem} throws and the entire transaction — including the
     * payment record and the inventory commit — rolls back. Marking the order paid first would
     * leave a paid order whose coupon was never consumed.
     */
    private void settleSuccessfulPayment(Order order) {
        inventoryService.commitForOrder(order);

        Optional.ofNullable(order.getCouponId()).ifPresent(couponService::redeem);

        orderService.markPaid(order);
        log.info("Order {} paid successfully", order.getOrderNumber());
    }

    /** Persists the attempt. Declines are kept: an order's payment history is append-only. */
    private Payment recordAttempt(Order order, PaymentRequest request, GatewayResult result) {
        Instant now = clock.instant();

        return paymentRepository.save(Payment.builder()
                .transactionReference(generateTransactionReference())
                .order(order)
                .method(request.method())
                .status(result.authorised() ? PaymentStatus.SUCCEEDED : PaymentStatus.DECLINED)
                .amount(order.getTotalAmount())
                .failureReason(result.failureReason())
                .cardLastFour(request.cardLastFour())
                .processedAt(now)
                .build());
    }

    /**
     * Enforces the rule bean validation cannot express: a card number is mandatory for
     * {@code CREDIT_CARD} and meaningless otherwise.
     *
     * <p>A card number supplied alongside a non-card method is ignored rather than rejected, so a
     * client that always sends the field does not have to special-case its request builder.
     */
    private void validateCardDetails(PaymentRequest request) {
        if (!request.method().requiresCardDetails()) {
            return;
        }

        if (!request.hasCardNumber()) {
            throw new BusinessRuleException(
                    "CARD_DETAILS_REQUIRED", "A card number is required for %s payments".formatted(request.method()));
        }

        // The @Pattern on the DTO only guarantees 13-19 digits; this checks the number is real.
        if (!LuhnValidator.isValid(request.cardNumber())) {
            throw new BusinessRuleException("INVALID_CARD_NUMBER", "The card number failed its checksum");
        }
    }

    private String generateTransactionReference() {
        byte[] bytes = new byte[REFERENCE_BYTES];
        secureRandom.nextBytes(bytes);
        return "TXN-" + HexFormat.of().withUpperCase().formatHex(bytes);
    }
}
