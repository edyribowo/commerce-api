package com.playground.commerce.entity.payment;

/**
 * Outcome of a payment attempt.
 *
 * <p>{@link #DECLINED} and a gateway timeout are deliberately different things: a decline is a
 * completed conversation that produced a "no" and is recorded, whereas a timeout produces no
 * payment record at all and surfaces as {@code 502}. Retry logic must treat them differently,
 * which makes this distinction the natural subject of self-healing experiments.
 */
public enum PaymentStatus {

    /** The gateway authorised the charge. The order has moved to PAID. */
    SUCCEEDED,

    /** The gateway refused the charge. The order remains PENDING_PAYMENT and may be retried. */
    DECLINED
}
