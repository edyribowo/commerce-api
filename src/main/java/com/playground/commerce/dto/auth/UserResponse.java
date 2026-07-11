package com.playground.commerce.dto.auth;

import com.playground.commerce.entity.user.Role;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** A user, as seen by a client. Note the absence of any password field — deliberate and permanent. */
@Schema(description = "Public view of a registered account")
public record UserResponse(Long id, String email, String fullName, Role role, Instant createdAt) {}
