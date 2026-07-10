package com.playground.commerce.config.security;

import com.playground.commerce.common.exception.UnauthorizedException;

import java.util.Optional;

/**
 * Holds the authenticated caller for the current request thread.
 *
 * <p>{@link AuthInterceptor} sets it before the handler runs and <em>always</em> clears it in
 * {@code afterCompletion}. Failing to clear would leak one user's identity into the next request
 * served by the same pooled thread — the classic {@code ThreadLocal} bug, and one worth writing
 * a regression test for.
 */
public final class CurrentUserContext {

    private static final ThreadLocal<AuthenticatedUser> CURRENT = new ThreadLocal<>();

    private CurrentUserContext() {
        throw new AssertionError("Utility class must not be instantiated");
    }

    static void set(AuthenticatedUser user) {
        CURRENT.set(user);
    }

    static void clear() {
        CURRENT.remove();
    }

    /** The caller, when the request was authenticated. */
    public static Optional<AuthenticatedUser> find() {
        return Optional.ofNullable(CURRENT.get());
    }

    /**
     * The caller, on an endpoint that requires one.
     *
     * @throws UnauthorizedException if no caller is bound — which means a handler was reached
     *     without {@link RequireAuth}, i.e. a wiring bug rather than a client error
     */
    public static AuthenticatedUser require() {
        return find().orElseThrow(() -> new UnauthorizedException(
                "AUTHENTICATION_REQUIRED", "This endpoint requires an authenticated user"));
    }
}
