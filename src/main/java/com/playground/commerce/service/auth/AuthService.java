package com.playground.commerce.service.auth;

import com.playground.commerce.common.exception.ConflictException;
import com.playground.commerce.common.exception.UnauthorizedException;
import com.playground.commerce.dto.auth.AuthResponse;
import com.playground.commerce.dto.auth.LoginRequest;
import com.playground.commerce.dto.auth.RegisterRequest;
import com.playground.commerce.entity.user.AuthToken;
import com.playground.commerce.entity.user.Role;
import com.playground.commerce.entity.user.User;
import com.playground.commerce.mapper.user.UserMapper;
import com.playground.commerce.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registration and login.
 *
 * <h2>Domain: Authentication</h2>
 * A leaf domain — it depends on nothing else, and everything else depends on the identity it
 * establishes. A change here therefore has the widest possible blast radius: every authenticated
 * endpoint in every other domain. That asymmetry is intentional, and is the single most useful
 * fact a test-impact-analysis experiment can learn from this codebase.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final UserMapper userMapper;

    /**
     * Creates an account and logs it straight in.
     *
     * <p>New accounts always receive {@link Role#USER}. Privilege escalation is not a self-service
     * operation; the seeded admin exists only so the catalogue endpoints have something to test.
     *
     * @throws ConflictException if the email is already registered
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());

        // Checked here for a clean 409; the unique constraint on users.email is the real guarantee
        // and would still catch a concurrent duplicate registration.
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("EMAIL_ALREADY_REGISTERED", "An account with this email already exists");
        }

        User user = userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(request.password()))
                .fullName(request.fullName().trim())
                .role(Role.USER)
                .active(true)
                .build());

        log.info("Registered new user id={} email={}", user.getId(), user.getEmail());
        return issueTokenFor(user);
    }

    /**
     * Exchanges credentials for a bearer token.
     *
     * <p>An unknown email and a wrong password both fail as {@code INVALID_CREDENTIALS}. Reporting
     * them differently would turn this endpoint into an account-enumeration oracle.
     *
     * @throws UnauthorizedException if the credentials do not match an active account
     */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = userRepository
                .findByEmailIgnoreCase(normalizeEmail(request.email()))
                .orElseThrow(AuthService::invalidCredentials);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.debug("Failed login attempt for email={}", user.getEmail());
            throw invalidCredentials();
        }

        // A disabled account gets its own code: the credentials were right, so telling the user
        // to check their password would send them in circles.
        if (!user.isActive()) {
            throw new UnauthorizedException("ACCOUNT_DISABLED", "This account has been disabled");
        }

        return issueTokenFor(user);
    }

    private AuthResponse issueTokenFor(User user) {
        AuthToken token = tokenService.issue(user);
        return AuthResponse.of(token.getToken(), token.getExpiresAt(), userMapper.toResponse(user));
    }

    private static UnauthorizedException invalidCredentials() {
        return new UnauthorizedException("INVALID_CREDENTIALS", "Email or password is incorrect");
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
