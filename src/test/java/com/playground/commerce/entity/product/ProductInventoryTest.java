package com.playground.commerce.entity.product;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The inventory state machine on {@link Product}.
 *
 * <p>Three domains drive these transitions — Checkout reserves, Payment commits, Order cancellation
 * releases or restocks. The invariant they all rely on is that {@code availableQuantity} never goes
 * negative and {@code reservedQuantity} never exceeds {@code stockQuantity}.
 */
@DisplayName("Product inventory")
class ProductInventoryTest {

    private Product product;

    @BeforeEach
    void setUp() {
        product = Product.builder()
                .sku("SKU-TEST-001")
                .name("Test Product")
                .category("Test")
                .price(new BigDecimal("10.00"))
                .stockQuantity(10)
                .reservedQuantity(0)
                .active(true)
                .build();
    }

    @Test
    @DisplayName("availability is on-hand stock minus reservations")
    void availabilityExcludesReservations() {
        product.reserve(3);

        assertThat(product.getStockQuantity()).isEqualTo(10);
        assertThat(product.getReservedQuantity()).isEqualTo(3);
        assertThat(product.getAvailableQuantity()).isEqualTo(7);
    }

    @Test
    @DisplayName("reserving does not move on-hand stock, so it is trivially reversible")
    void reserveThenReleaseRestoresStartingState() {
        product.reserve(4);
        product.release(4);

        assertThat(product.getStockQuantity()).isEqualTo(10);
        assertThat(product.getReservedQuantity()).isZero();
        assertThat(product.getAvailableQuantity()).isEqualTo(10);
    }

    @Test
    @DisplayName("committing a reservation sells the units: stock drops, availability does not")
    void commitDropsStockButNotAvailability() {
        product.reserve(4);
        int availableWhileReserved = product.getAvailableQuantity();

        product.commitReservation(4);

        assertThat(product.getStockQuantity()).isEqualTo(6);
        assertThat(product.getReservedQuantity()).isZero();
        // The units left the reserved pool and physical stock together, so nothing became newly
        // buyable. This is the property that distinguishes commit from release.
        assertThat(product.getAvailableQuantity()).isEqualTo(availableWhileReserved).isEqualTo(6);
    }

    @Test
    @DisplayName("restocking a sold unit returns it to stock, unreserved")
    void restockAfterCommit() {
        product.reserve(2);
        product.commitReservation(2);

        product.restock(2);

        assertThat(product.getStockQuantity()).isEqualTo(10);
        assertThat(product.getReservedQuantity()).isZero();
        assertThat(product.getAvailableQuantity()).isEqualTo(10);
    }

    @Test
    @DisplayName("reserving the entire stock leaves nothing available but does not fail")
    void reserveExactlyAllStock() {
        product.reserve(10);

        assertThat(product.getAvailableQuantity()).isZero();
        assertThat(product.hasAvailable(1)).isFalse();
        assertThat(product.hasAvailable(0)).isTrue();
    }

    @Test
    @DisplayName("reserving more than is available throws and changes nothing")
    void reserveBeyondAvailabilityThrows() {
        product.reserve(8);

        assertThatThrownBy(() -> product.reserve(3))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("only 2 available");

        assertThat(product.getReservedQuantity()).isEqualTo(8);
    }

    @Test
    @DisplayName("releasing more than is reserved throws rather than inventing stock")
    void releaseBeyondReservedThrows() {
        product.reserve(2);

        assertThatThrownBy(() -> product.release(3))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("only 2 reserved");

        assertThat(product.getReservedQuantity()).isEqualTo(2);
    }

    @Test
    @DisplayName("committing more than is reserved throws rather than overselling")
    void commitBeyondReservedThrows() {
        product.reserve(2);

        assertThatThrownBy(() -> product.commitReservation(3))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("only 2 reserved");

        assertThat(product.getStockQuantity()).isEqualTo(10);
        assertThat(product.getReservedQuantity()).isEqualTo(2);
    }

    @ParameterizedTest(name = "quantity {0}")
    @ValueSource(ints = {0, -1, -100})
    @DisplayName("every transition rejects a non-positive quantity")
    void rejectsNonPositiveQuantities(int quantity) {
        assertThatThrownBy(() -> product.reserve(quantity)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> product.release(quantity)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> product.commitReservation(quantity)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> product.restock(quantity)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("the full checkout-to-payment path sells exactly the reserved units")
    void reserveThenCommitSellsExactlyOnce() {
        // Two shoppers reserve; only one pays. The unpaid reservation is released.
        product.reserve(3);
        product.reserve(2);

        product.commitReservation(3);
        product.release(2);

        assertThat(product.getStockQuantity()).isEqualTo(7);
        assertThat(product.getReservedQuantity()).isZero();
        assertThat(product.getAvailableQuantity()).isEqualTo(7);
    }
}
