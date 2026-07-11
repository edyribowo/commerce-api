package com.playground.commerce.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "New account registration")
public record RegisterRequest(
        @Schema(example = "shopper@commerce.io")
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a well-formed address")
        @Size(max = 255, message = "Email must not exceed 255 characters")
        String email,

        /*
         * The policy is expressed as one regex with a message that states every rule, so a client
         * receives complete feedback in a single round trip rather than discovering the rules one
         * rejection at a time.
         */
        @Schema(example = "Password123!", description = "Min 8 chars, with an uppercase letter, a lowercase letter, and a digit")
        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$",
                message = "Password must contain an uppercase letter, a lowercase letter, and a digit")
        String password,

        @Schema(example = "Ada Lovelace")
        @NotBlank(message = "Full name is required")
        @Size(max = 120, message = "Full name must not exceed 120 characters")
        String fullName) {}
