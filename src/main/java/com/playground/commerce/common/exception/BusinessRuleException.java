package com.playground.commerce.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Raised when a request is well-formed but violates a domain rule — an expired coupon,
 * a cart below the minimum purchase amount, an order in the wrong state.
 *
 * <p>Maps to {@code 422 Unprocessable Entity}, which distinguishes a rejected-but-valid
 * request from a malformed one ({@code 400}).
 */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String errorCode, String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, errorCode, message);
    }
}
