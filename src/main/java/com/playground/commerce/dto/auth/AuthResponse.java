package com.playground.commerce.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * The result of a successful register or login.
 *
 * @param token     opaque bearer token; send as {@code Authorization: Bearer <token>}
 * @param expiresAt when the token stops working
 * @param user      the authenticated account
 */
@Schema(description = "Issued bearer token and the account it belongs to")
public record AuthResponse(String token, String tokenType, Instant expiresAt, UserResponse user) {

    public static AuthResponse of(String token, Instant expiresAt, UserResponse user) {
        return new AuthResponse(token, "Bearer", expiresAt, user);
    }
}
