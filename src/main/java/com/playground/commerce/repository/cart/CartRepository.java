package com.playground.commerce.repository.cart;

import com.playground.commerce.entity.cart.Cart;
import com.playground.commerce.entity.cart.CartStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CartRepository extends JpaRepository<Cart, Long> {

    /** A user has at most one cart in a given status; {@link CartStatus#ACTIVE} is the interesting one. */
    Optional<Cart> findByUserIdAndStatus(Long userId, CartStatus status);
}
