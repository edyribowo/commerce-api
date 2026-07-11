package com.playground.commerce.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Base type for every error this API raises deliberately.
 *
 * <p>Each exception carries both the HTTP status to return and a stable, machine-readable
 * {@code errorCode}. Automated tests should assert against the code rather than the
 * human-readable message, so that rewording a message never breaks a regression suite.
 */
@Getter
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    protected ApiException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }
}
