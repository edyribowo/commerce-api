package com.playground.commerce.entity.payment;

import com.playground.commerce.entity.BaseEntity;
import com.playground.commerce.entity.order.Order;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A single payment attempt against an order.
 *
 * <p>Attempts are append-only: a declined attempt is kept and a retry writes a new row. That
 * gives an order a full payment history, and gives root-cause-analysis experiments something
 * to read.
 *
 * <p>Card numbers are never persisted — only the last four digits, which is what a real
 * processor would retain.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "payments")
public class Payment extends BaseEntity {

    /** Gateway-issued reference. Format: {@code TXN-XXXXXXXXXXXX}. */
    @Column(name = "transaction_reference", nullable = false, unique = true, length = 40)
    private String transactionReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private PaymentStatus status;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    /** Populated only for declines; the gateway's stated reason. */
    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    /** Last four digits of the card, or {@code null} for non-card methods. */
    @Column(name = "card_last_four", length = 4)
    private String cardLastFour;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    public boolean isSuccessful() {
        return status == PaymentStatus.SUCCEEDED;
    }
}
