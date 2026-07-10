package com.playground.commerce.entity.cart;

import com.playground.commerce.common.util.MoneyUtils;
import com.playground.commerce.entity.BaseEntity;
import com.playground.commerce.entity.product.Product;
import com.playground.commerce.entity.user.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A shopper's basket.
 *
 * <p>Owns its items via cascade + orphan removal, so removing an item from the collection
 * deletes the row. The subtotal is computed, never stored — a stored total is exactly the
 * kind of denormalised field that drifts out of sync and hides bugs.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "carts")
public class Cart extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private CartStatus status = CartStatus.ACTIVE;

    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Builder.Default
    private List<CartItem> items = new ArrayList<>();

    /** Sum of every line total. Always recomputed from the items. */
    public BigDecimal getSubtotal() {
        return MoneyUtils.normalize(
                items.stream().map(CartItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public int getTotalItemCount() {
        return items.stream().mapToInt(CartItem::getQuantity).sum();
    }

    public Optional<CartItem> findItemByProduct(Product product) {
        return items.stream()
                .filter(item -> item.getProduct().getId().equals(product.getId()))
                .findFirst();
    }

    public Optional<CartItem> findItemById(Long itemId) {
        return items.stream().filter(item -> itemId.equals(item.getId())).findFirst();
    }

    /**
     * Adds a product, or bumps the quantity if that product is already present.
     *
     * <p>Re-adding does <em>not</em> refresh the snapshotted unit price: the shopper keeps
     * the price they first saw for that line.
     */
    public CartItem addOrIncrement(Product product, int quantity) {
        return findItemByProduct(product)
                .map(existing -> {
                    existing.increaseQuantityBy(quantity);
                    return existing;
                })
                .orElseGet(() -> {
                    CartItem item = CartItem.builder()
                            .cart(this)
                            .product(product)
                            .quantity(quantity)
                            .unitPrice(MoneyUtils.normalize(product.getPrice()))
                            .build();
                    items.add(item);
                    return item;
                });
    }

    /** @return {@code true} when an item was present and removed */
    public boolean removeItemById(Long itemId) {
        return items.removeIf(item -> itemId.equals(item.getId()));
    }

    public void clear() {
        items.clear();
    }

    /** Marks the cart as spent once checkout has produced an order. */
    public void markConverted() {
        this.status = CartStatus.CONVERTED;
    }
}
