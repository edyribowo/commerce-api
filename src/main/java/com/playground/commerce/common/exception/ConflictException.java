package com.playground.commerce.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Raised when a request collides with existing state — a duplicate email, or stock
 * that another checkout already reserved. Maps to {@code 409 Conflict}.
 */
public class ConflictException extends ApiException {

    public ConflictException(String errorCode, String message) {
        super(HttpStatus.CONFLICT, errorCode, message);
    }
}
