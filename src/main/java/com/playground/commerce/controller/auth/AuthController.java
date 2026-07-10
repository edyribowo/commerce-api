package com.playground.commerce.controller.auth;

import com.playground.commerce.dto.auth.AuthResponse;
import com.playground.commerce.dto.auth.LoginRequest;
import com.playground.commerce.dto.auth.RegisterRequest;
import com.playground.commerce.service.auth.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registration and login.
 *
 * <p>Controllers in this project do three things and nothing else: bind and validate input, call a
 * service, and choose an HTTP status. Business rules live in the service; error rendering lives in
 * {@code GlobalExceptionHandler}. Keeping them this thin is what lets test impact analysis treat a
 * controller change as low-risk and a service change as high-risk.
 *
 * <p>{@link SecurityRequirements} with no entries clears the global bearer requirement declared in
 * {@code OpenApiConfig} — a caller cannot be expected to hold a token before they have one.
 */
@Tag(name = "Authentication", description = "Register an account and exchange credentials for a bearer token")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@SecurityRequirements
public class AuthController {

    private final AuthService authService;

    /** {@code 201 Created}: this call brings a new user resource into existence. */
    @Operation(
            summary = "Register a new account",
            description = "Creates a USER account and immediately issues a bearer token. "
                    + "Fails with 409 if the email is taken.")
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    /**
     * {@code 200 OK}, not {@code 201}: a token is minted, but the client did not create a resource
     * it can subsequently address by URL.
     */
    @Operation(
            summary = "Log in",
            description = "Exchanges credentials for a bearer token. "
                    + "An unknown email and a wrong password both return 401 INVALID_CREDENTIALS.")
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }
}
