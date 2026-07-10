package com.playground.commerce.service.auth;

import com.playground.commerce.common.exception.UnauthorizedException;
import com.playground.commerce.config.CommerceProperties;
import com.playground.commerce.config.security.AuthenticatedUser;
import com.playground.commerce.entity.user.AuthToken;
import com.playground.commerce.entity.user.User;
import com.playground.commerce.repository.user.AuthTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Issues and resolves opaque bearer tokens.
 *
 * <p>Tokens are 256 bits of {@link SecureRandom} output, hex-encoded. They are opaque — they
 * carry no claims — so revocation is a database update rather than a blocklist, at the cost of
 * one lookup per request. For a playground that trade is the right way round: it keeps the
 * mechanism inspectable through the H2 console.
 *
 * <p>{@link Clock} is injected rather than calling {@code Instant.now()} so expiry can be tested
 * without sleeping.
 */
@Service
@RequiredArgsConstructor
public class TokenService {

    private static final int TOKEN_BYTES = 32;

    private final AuthTokenRepository authTokenRepository;
    private final CommerceProperties properties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    /** Mints a fresh token for a user who has just proven their identity. */
    @Transactional
    public AuthToken issue(User user) {
        Instant now = clock.instant();

        AuthToken token = AuthToken.builder()
                .token(generateTokenValue())
                .user(user)
                .expiresAt(now.plus(properties.auth().tokenValidity()))
                .revoked(false)
                .build();

        return authTokenRepository.save(token);
    }

    /**
     * Resolves a raw bearer token to its owner.
     *
     * <p>An unknown, revoked, and expired token all fail — with distinct error codes, because a
     * client should retry an expired token by logging in again but must not retry an unknown one.
     *
     * @throws UnauthorizedException when the token cannot be used
     */
    @Transactional(readOnly = true)
    public AuthenticatedUser resolve(String rawToken) {
        AuthToken authToken = authTokenRepository
                .findByToken(rawToken)
                .orElseThrow(() -> new UnauthorizedException("INVALID_TOKEN", "The provided token is not recognised"));

        if (authToken.isRevoked()) {
            throw new UnauthorizedException("TOKEN_REVOKED", "The provided token has been revoked");
        }
        if (!authToken.isUsableAt(clock.instant())) {
            throw new UnauthorizedException("TOKEN_EXPIRED", "The provided token has expired");
        }

        User user = authToken.getUser();
        if (!user.isActive()) {
            throw new UnauthorizedException("ACCOUNT_DISABLED", "This account has been disabled");
        }

        return AuthenticatedUser.from(user);
    }

    /** Revokes a token. Idempotent: revoking an already-revoked token is a no-op. */
    @Transactional
    public void revoke(String rawToken) {
        authTokenRepository.findByToken(rawToken).ifPresent(token -> token.setRevoked(true));
    }

    private String generateTokenValue() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
