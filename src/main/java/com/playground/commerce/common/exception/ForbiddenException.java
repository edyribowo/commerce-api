package com.playground.commerce.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Raised when the caller is authenticated but lacks the right to act — a shopper touching
 * another shopper's order, or a non-admin mutating the catalogue. Maps to {@code 403 Forbidden}.
 */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String errorCode, String message) {
        super(HttpStatus.FORBIDDEN, errorCode, message);
    }
}
