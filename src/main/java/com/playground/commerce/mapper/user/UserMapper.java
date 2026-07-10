package com.playground.commerce.mapper.user;

import com.playground.commerce.dto.auth.UserResponse;
import com.playground.commerce.entity.user.User;
import org.springframework.stereotype.Component;

/**
 * Entity-to-DTO translation for users.
 *
 * <p>Mappers are stateless Spring beans with no repository dependencies. Keeping them free of
 * lookups means a mapping can never trigger a hidden query, and each one can be tested with a
 * plain object and no context.
 */
@Component
public class UserMapper {

    /** Note there is no path by which {@code passwordHash} can reach a response. */
    public UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(), user.getEmail(), user.getFullName(), user.getRole(), user.getCreatedAt());
    }
}
