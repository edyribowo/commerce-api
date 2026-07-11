package com.playground.commerce.common.exception;

import org.springframework.http.HttpStatus;

/** Raised when credentials are absent, malformed, or expired. Maps to {@code 401 Unauthorized}. */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String errorCode, String message) {
        super(HttpStatus.UNAUTHORIZED, errorCode, message);
    }
}
