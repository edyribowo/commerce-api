package com.playground.commerce.config.security;

import com.playground.commerce.entity.user.Role;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller class or handler method as requiring an authenticated caller.
 *
 * <p>Placed on the handler rather than expressed as a URL pattern in configuration: a route can
 * then be renamed without silently losing its protection, and reading the controller tells you
 * exactly who may call it. {@link AuthInterceptor} enforces it.
 *
 * <p>A method-level annotation overrides a class-level one.
 */
@Documented
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireAuth {

    /** The minimum role required. {@link Role#ADMIN} always satisfies {@link Role#USER}. */
    Role value() default Role.USER;
}
