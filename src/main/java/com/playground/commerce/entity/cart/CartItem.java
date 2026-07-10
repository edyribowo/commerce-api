package com.playground.commerce.entity.cart;

import com.playground.commerce.common.util.MoneyUtils;
import com.playground.commerce.entity.BaseEntity;
import com.playground.commerce.entity.product.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/** A single product line within a cart. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "cart_items")
public class CartItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cart_id", nullable = false)
    private Cart cart;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false)
    private int quantity;

    /**
     * The product's price at the moment it entered the cart.
     *
     * <p>Snapshotted rather than read live from the product, so that a catalogue price change
     * cannot silently re-price a cart a shopper is already looking at. Checkout re-reads this
     * value, which is what makes "admin edits price mid-checkout" a testable scenario.
     */
    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    /** Line total: snapshotted unit price times quantity. */
    public BigDecimal getLineTotal() {
        return MoneyUtils.multiply(unitPrice, quantity);
    }

    public void increaseQuantityBy(int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Increment must be positive, was " + amount);
        }
        this.quantity += amount;
    }
}
