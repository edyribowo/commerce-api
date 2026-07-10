package com.playground.commerce.repository.payment;

import com.playground.commerce.entity.payment.Payment;
import com.playground.commerce.entity.payment.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /** Full attempt history for an order, oldest first — declines included. */
    List<Payment> findByOrderIdOrderByProcessedAtAsc(Long orderId);

    /** Guards against double-charging an order that is already paid. */
    boolean existsByOrderIdAndStatus(Long orderId, PaymentStatus status);
}
