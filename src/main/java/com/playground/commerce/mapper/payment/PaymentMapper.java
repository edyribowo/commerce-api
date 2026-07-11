package com.playground.commerce.mapper.payment;

import com.playground.commerce.common.util.MoneyUtils;
import com.playground.commerce.dto.payment.PaymentResponse;
import com.playground.commerce.entity.payment.Payment;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

    public PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getTransactionReference(),
                payment.getOrder().getId(),
                payment.getOrder().getOrderNumber(),
                payment.getMethod(),
                payment.getStatus(),
                MoneyUtils.normalize(payment.getAmount()),
                payment.getFailureReason(),
                payment.getCardLastFour(),
                payment.getOrder().getStatus(),
                payment.getProcessedAt());
    }
}
