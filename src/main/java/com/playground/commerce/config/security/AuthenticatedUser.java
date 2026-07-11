package com.playground.commerce.config.security;

import com.playground.commerce.entity.user.Role;
import com.playground.commerce.entity.user.User;

/**
 * The caller's identity for the duration of one request.
 *
 * <p>An immutable projection of {@link User} rather than the entity itself, so a controller
 * cannot accidentally mutate a managed entity or trigger a lazy load outside a transaction.
 */
public record AuthenticatedUser(Long id, String email, Role role) {

    public static AuthenticatedUser from(User user) {
        return new AuthenticatedUser(user.getId(), user.getEmail(), user.getRole());
    }

    public boolean hasRole(Role required) {
        return role.satisfies(required);
    }
}
