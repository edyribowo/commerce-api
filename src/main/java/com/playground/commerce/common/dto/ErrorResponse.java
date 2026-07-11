package com.playground.commerce.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

/**
 * The single error shape returned by every failing endpoint.
 *
 * @param timestamp  when the failure was rendered
 * @param status     HTTP status code, repeated in the body for clients that only log payloads
 * @param errorCode  stable machine-readable identifier — assert on this in automated tests
 * @param message    human-readable explanation; may be reworded without notice
 * @param path       the request URI that failed
 * @param fieldErrors per-field detail, present only for bean-validation failures
 */
@Schema(description = "Uniform error payload returned by all endpoints")
public record ErrorResponse(
        Instant timestamp,
        int status,
        String errorCode,
        String message,
        String path,
        List<FieldValidationError> fieldErrors) {

    public static ErrorResponse of(int status, String errorCode, String message, String path) {
        return new ErrorResponse(Instant.now(), status, errorCode, message, path, null);
    }

    public static ErrorResponse withFieldErrors(
            int status, String errorCode, String message, String path, List<FieldValidationError> fieldErrors) {
        return new ErrorResponse(Instant.now(), status, errorCode, message, path, fieldErrors);
    }

    /** A single bean-validation failure. */
    @Schema(description = "A single field-level validation failure")
    public record FieldValidationError(String field, Object rejectedValue, String message) {}
}
