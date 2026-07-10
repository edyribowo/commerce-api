package com.playground.commerce.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Raised when the simulated downstream payment gateway is unreachable or times out.
 *
 * <p>Distinct from a <em>declined</em> payment: a decline is a successful conversation with
 * the gateway that produced a "no", whereas this means we never got an answer. Maps to
 * {@code 502 Bad Gateway} and is the intended target of future retry / self-healing experiments.
 */
public class PaymentGatewayException extends ApiException {

    public PaymentGatewayException(String errorCode, String message) {
        super(HttpStatus.BAD_GATEWAY, errorCode, message);
    }
}
