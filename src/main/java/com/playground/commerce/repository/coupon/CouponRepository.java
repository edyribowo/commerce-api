package com.playground.commerce.repository.coupon;

import com.playground.commerce.entity.coupon.Coupon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CouponRepository extends JpaRepository<Coupon, Long> {

    /** Coupon codes are case-insensitive: shoppers type {@code save10}, marketing prints {@code SAVE10}. */
    Optional<Coupon> findByCodeIgnoreCase(String code);
}
