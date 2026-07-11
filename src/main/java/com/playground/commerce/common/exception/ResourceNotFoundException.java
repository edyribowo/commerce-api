package com.playground.commerce.common.exception;

import org.springframework.http.HttpStatus;

/** Raised when a requested entity does not exist. Maps to {@code 404 Not Found}. */
public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String errorCode, String message) {
        super(HttpStatus.NOT_FOUND, errorCode, message);
    }

    /** Convenience factory producing a consistent {@code <RESOURCE>_NOT_FOUND} code. */
    public static ResourceNotFoundException of(String resource, Object identifier) {
        return new ResourceNotFoundException(
                resource.toUpperCase() + "_NOT_FOUND",
                "%s not found: %s".formatted(resource, identifier));
    }
}
