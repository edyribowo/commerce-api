package com.playground.commerce.config.security;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the authenticated caller into a controller method parameter.
 *
 * <pre>{@code
 * @GetMapping
 * @RequireAuth
 * public CartResponse getCart(@CurrentUser AuthenticatedUser user) { ... }
 * }</pre>
 *
 * <p>{@link Parameter}{@code (hidden = true)} keeps this server-side parameter out of the
 * generated OpenAPI document — clients supply a header, not a user object.
 */
@Documented
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Parameter(in = ParameterIn.DEFAULT, hidden = true)
public @interface CurrentUser {}
