package com.playground.commerce.entity.product;

import com.playground.commerce.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * A catalogue item and its inventory position.
 *
 * <h2>Why inventory lives here</h2>
 * Stock is split into {@code stockQuantity} (physically on hand) and {@code reservedQuantity}
 * (spoken for by a checkout that has not yet been paid). Only their difference,
 * {@link #getAvailableQuantity()}, may be sold.
 *
 * <p>The three transitions below are the <em>only</em> supported way to move stock, and each
 * guards its own precondition. Keeping them on the entity rather than in a service means no
 * caller — Checkout, Payment, or Order cancellation — can drive inventory negative. That
 * single invariant is what makes this class the shared blast radius of three domains, and
 * therefore the most interesting node in the dependency graph.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "products")
public class Product extends BaseEntity {

    /** Optimistic lock. Two concurrent checkouts for the last unit: one commits, one retries. */
    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;

    @Column(nullable = false, unique = true, length = 40)
    private String sku;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false, length = 60)
    private String category;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    /** Units physically on hand, including any that are currently reserved. */
    @Column(name = "stock_quantity", nullable = false)
    @Builder.Default
    private int stockQuantity = 0;

    /** Units held by an unpaid checkout. Never exceeds {@code stockQuantity}. */
    @Column(name = "reserved_quantity", nullable = false)
    @Builder.Default
    private int reservedQuantity = 0;

    /** Inactive products stay queryable by id but cannot be added to a cart. */
    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    /** Units a new checkout is allowed to claim. */
    public int getAvailableQuantity() {
        return stockQuantity - reservedQuantity;
    }

    public boolean hasAvailable(int quantity) {
        return getAvailableQuantity() >= quantity;
    }

    /**
     * Checkout: hold units for an unpaid order. On-hand stock is untouched, so the reservation
     * is trivially reversible.
     *
     * @throws IllegalStateException when fewer units are available than requested
     */
    public void reserve(int quantity) {
        requirePositive(quantity);
        if (!hasAvailable(quantity)) {
            throw new IllegalStateException(
                    "Cannot reserve %d of SKU %s: only %d available".formatted(quantity, sku, getAvailableQuantity()));
        }
        reservedQuantity += quantity;
    }

    /**
     * Cancellation of an unpaid order: give the held units back without ever having shipped them.
     *
     * @throws IllegalStateException when more units are released than were reserved
     */
    public void release(int quantity) {
        requirePositive(quantity);
        if (reservedQuantity < quantity) {
            throw new IllegalStateException(
                    "Cannot release %d of SKU %s: only %d reserved".formatted(quantity, sku, reservedQuantity));
        }
        reservedQuantity -= quantity;
    }

    /**
     * Successful payment: the reservation becomes a sale. Units leave both the reserved pool
     * and physical stock at once, so availability is unchanged by this call.
     *
     * @throws IllegalStateException when more units are committed than were reserved
     */
    public void commitReservation(int quantity) {
        requirePositive(quantity);
        if (reservedQuantity < quantity) {
            throw new IllegalStateException(
                    "Cannot commit %d of SKU %s: only %d reserved".formatted(quantity, sku, reservedQuantity));
        }
        reservedQuantity -= quantity;
        stockQuantity -= quantity;
    }

    /** Cancellation of a paid order: the units come back on hand, unreserved. */
    public void restock(int quantity) {
        requirePositive(quantity);
        stockQuantity += quantity;
    }

    private static void requirePositive(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive, was " + quantity);
        }
    }
}
