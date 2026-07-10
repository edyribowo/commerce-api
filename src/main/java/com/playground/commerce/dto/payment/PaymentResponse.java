package com.playground.commerce.dto.payment;

import com.playground.commerce.entity.order.OrderStatus;
import com.playground.commerce.entity.payment.PaymentMethod;
import com.playground.commerce.entity.payment.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The result of a payment attempt.
 *
 * <p>A decline is returned as {@code 200} with {@code status = DECLINED}, not as an error status.
 * The request was processed correctly and produced a durable record; the <em>charge</em> failed,
 * not the API call. Clients branch on {@code status}. A gateway timeout, by contrast, produces no
 * record and surfaces as {@code 502}.
 */
@Schema(description = "Outcome of a payment attempt")
public record PaymentResponse(
        Long id,
        String transactionReference,
        Long orderId,
        String orderNumber,
        PaymentMethod method,
        PaymentStatus status,
        BigDecimal amount,
        @Schema(description = "Present only when status is DECLINED")
        String failureReason,
        String cardLastFour,
        @Schema(description = "The order's status after this attempt")
        OrderStatus orderStatus,
        Instant processedAt) {}
