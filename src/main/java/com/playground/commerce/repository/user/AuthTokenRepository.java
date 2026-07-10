package com.playground.commerce.repository.user;

import com.playground.commerce.entity.user.AuthToken;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AuthTokenRepository extends JpaRepository<AuthToken, Long> {

    /**
     * Resolves a bearer token to its owner.
     *
     * <p>The user is fetched eagerly: this runs on every authenticated request, and the caller
     * always needs the user's id and role, so a lazy proxy would only add a second query.
     */
    @EntityGraph(attributePaths = "user")
    Optional<AuthToken> findByToken(String token);
}
