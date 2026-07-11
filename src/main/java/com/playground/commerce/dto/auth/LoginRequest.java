package com.playground.commerce.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Credentials exchanged for a bearer token")
public record LoginRequest(
        @Schema(example = "demo@commerce.io")
        @NotBlank(message = "Email is required")
        String email,

        /*
         * Deliberately not @Pattern-validated. Enforcing the password policy on login would let an
         * attacker distinguish "wrong shape" from "wrong password", and would lock out any account
         * created before the policy tightened.
         */
        @Schema(example = "Password123!")
        @NotBlank(message = "Password is required")
        String password) {}
