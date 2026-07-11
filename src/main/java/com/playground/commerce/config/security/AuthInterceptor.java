package com.playground.commerce.config.security;

import com.playground.commerce.common.exception.ForbiddenException;
import com.playground.commerce.common.exception.UnauthorizedException;
import com.playground.commerce.service.auth.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Optional;

/**
 * Enforces {@link RequireAuth} and binds the caller to {@link CurrentUserContext}.
 *
 * <p>Runs for every request. When the handler is unprotected, a supplied token is still resolved
 * on a best-effort basis so that endpoints can behave differently for known callers without
 * demanding a login; a bad token there is simply ignored.
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenService tokenService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // Static resources, the Swagger UI, and the H2 console are not handler methods.
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        Optional<RequireAuth> requirement = findRequirement(handlerMethod);
        Optional<String> token = extractBearerToken(request);

        if (requirement.isEmpty()) {
            // Public endpoint. Identify the caller if we cheaply can, but never reject them.
            token.ifPresent(this::bindQuietly);
            return true;
        }

        String rawToken = token.orElseThrow(() -> new UnauthorizedException(
                "MISSING_AUTH_HEADER", "Expected an 'Authorization: Bearer <token>' header"));

        // Throws with a specific code for unknown / revoked / expired tokens.
        AuthenticatedUser user = tokenService.resolve(rawToken);

        if (!user.hasRole(requirement.get().value())) {
            throw new ForbiddenException(
                    "INSUFFICIENT_ROLE",
                    "This endpoint requires the %s role".formatted(requirement.get().value()));
        }

        CurrentUserContext.set(user);
        return true;
    }

    /**
     * Unbinds the caller.
     *
     * <p>Runs even when the handler threw, because the servlet container reuses threads: leaving
     * an identity bound here would hand it to whoever is served next on this thread.
     */
    @Override
    public void afterCompletion(
            HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        CurrentUserContext.clear();
    }

    /** A method-level {@link RequireAuth} wins over one declared on the controller class. */
    private Optional<RequireAuth> findRequirement(HandlerMethod handlerMethod) {
        RequireAuth onMethod = handlerMethod.getMethodAnnotation(RequireAuth.class);
        return onMethod != null
                ? Optional.of(onMethod)
                : Optional.ofNullable(handlerMethod.getBeanType().getAnnotation(RequireAuth.class));
    }

    private Optional<String> extractBearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return Optional.empty();
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? Optional.empty() : Optional.of(token);
    }

    /** Best-effort identification on a public endpoint; an unusable token leaves the caller anonymous. */
    private void bindQuietly(String rawToken) {
        try {
            CurrentUserContext.set(tokenService.resolve(rawToken));
        } catch (UnauthorizedException ignored) {
            // Public endpoint: an unusable token is indistinguishable from no token at all.
        }
    }
}
