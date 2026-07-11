package com.playground.commerce.service.product;

import com.playground.commerce.common.exception.ConflictException;
import com.playground.commerce.common.exception.ResourceNotFoundException;
import com.playground.commerce.entity.order.Order;
import com.playground.commerce.entity.order.OrderItem;
import com.playground.commerce.entity.product.Product;
import com.playground.commerce.repository.product.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.function.ObjIntConsumer;

/**
 * Moves stock between the "on hand", "reserved", and "sold" positions.
 *
 * <h2>Domain: Product (inventory)</h2>
 * This is the most depended-upon service in the application. Checkout reserves through it,
 * Payment commits through it, and Order cancellation releases or restocks through it. A change
 * here is a change to three domains at once — which makes it the highest-risk file in the
 * repository and the one a regression-selection experiment should always fan out from.
 *
 * <h2>Concurrency</h2>
 * Every mutation takes a {@code PESSIMISTIC_WRITE} lock on the product row before reading its
 * quantities. The {@code @Version} column on {@link Product} would detect a conflicting write,
 * but only at flush time — by which point the service has already decided that stock was
 * sufficient. Locking first makes "check availability, then reserve" atomic.
 *
 * <p>Rows are always locked in ascending product-id order. Two concurrent checkouts sharing
 * products acquire the same locks in the same sequence, so they queue rather than deadlock.
 *
 * <p>{@link Propagation#MANDATORY} on every method: these operations only make sense inside a
 * caller's transaction, alongside the order state change they accompany. Calling one standalone
 * is a programming error and fails loudly instead of half-committing.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final ProductRepository productRepository;

    /**
     * Checkout: hold each ordered line's units so no one else can buy them.
     *
     * @throws ConflictException if any line cannot be satisfied — no partial reservations are made,
     *     because the caller's transaction rolls back the whole checkout
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reserveForOrder(Order order) {
        applyToEachLine(order, (product, quantity) -> {
            if (!product.hasAvailable(quantity)) {
                throw new ConflictException(
                        "INSUFFICIENT_STOCK",
                        "Only %d units of '%s' are available, %d requested"
                                .formatted(product.getAvailableQuantity(), product.getName(), quantity));
            }
            product.reserve(quantity);
        });
        log.debug("Reserved inventory for order {}", order.getOrderNumber());
    }

    /**
     * Payment succeeded: reservations become sales. Both the reserved count and on-hand stock drop,
     * so availability is unchanged by this call.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void commitForOrder(Order order) {
        applyToEachLine(order, Product::commitReservation);
        log.debug("Committed inventory for order {}", order.getOrderNumber());
    }

    /**
     * An unpaid order was cancelled: hand the held units back. On-hand stock never moved, so only
     * the reservation is undone.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void releaseForOrder(Order order) {
        applyToEachLine(order, Product::release);
        log.debug("Released inventory reservations for order {}", order.getOrderNumber());
    }

    /**
     * A <em>paid</em> order was cancelled: the units were already sold, so they must physically
     * return to stock rather than merely be un-reserved.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void restockForOrder(Order order) {
        applyToEachLine(order, Product::restock);
        log.debug("Restocked inventory for cancelled paid order {}", order.getOrderNumber());
    }

    /**
     * Locks every product on the order in ascending id order, then applies {@code operation} to each.
     *
     * <p>The product is re-read under lock rather than reused from the order's lazy association:
     * the association may hold a stale copy loaded before another transaction changed the quantities.
     */
    private void applyToEachLine(Order order, ObjIntConsumer<Product> operation) {
        List<OrderItem> itemsInLockOrder = order.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .toList();

        for (OrderItem item : itemsInLockOrder) {
            Long productId = item.getProduct().getId();
            Product locked = productRepository
                    .findByIdForUpdate(productId)
                    .orElseThrow(() -> ResourceNotFoundException.of("Product", productId));

            operation.accept(locked, item.getQuantity());
        }
    }
}
