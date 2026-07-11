package com.playground.commerce.entity.order;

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

/**
 * A purchased line, frozen at the moment of checkout.
 *
 * <p>Both the product name and its unit price are copied here rather than read through the
 * {@link Product} association. An order is a historical record: renaming or re-pricing a
 * product must never rewrite what a customer already bought. The association is kept only
 * so cancellation can find the product whose inventory to return.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "order_items")
public class OrderItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    /** Copied at checkout; immune to later catalogue edits. */
    @Column(name = "product_name", nullable = false, length = 160)
    private String productName;

    @Column(name = "product_sku", nullable = false, length = 40)
    private String productSku;

    @Column(nullable = false)
    private int quantity;

    /** Copied at checkout; immune to later price changes. */
    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    public BigDecimal getLineTotal() {
        return MoneyUtils.multiply(unitPrice, quantity);
    }
}
