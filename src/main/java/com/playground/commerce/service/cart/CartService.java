package com.playground.commerce.service.cart;

import com.playground.commerce.common.exception.BusinessRuleException;
import com.playground.commerce.common.exception.ConflictException;
import com.playground.commerce.common.exception.ResourceNotFoundException;
import com.playground.commerce.dto.cart.AddCartItemRequest;
import com.playground.commerce.dto.cart.CartResponse;
import com.playground.commerce.entity.cart.Cart;
import com.playground.commerce.entity.cart.CartItem;
import com.playground.commerce.entity.cart.CartStatus;
import com.playground.commerce.entity.product.Product;
import com.playground.commerce.entity.user.User;
import com.playground.commerce.mapper.cart.CartMapper;
import com.playground.commerce.repository.cart.CartRepository;
import com.playground.commerce.repository.product.ProductRepository;
import com.playground.commerce.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The shopper's basket.
 *
 * <h2>Domain: Cart</h2>
 * Depends on Product (to validate what is being added). Depended upon by Coupon (to price a
 * preview) and Checkout (to build an order).
 *
 * <h2>Reservations</h2>
 * Adding to a cart reserves <em>nothing</em>. Stock is only held once checkout creates an order.
 * Two shoppers can therefore hold the last unit in their carts simultaneously, and the second to
 * check out loses. That is a deliberate, realistic race — and exactly the kind of behaviour an
 * AI-generated regression suite should be able to discover and pin down.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CartService {

    private final CartRepository cartRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final CartMapper cartMapper;

    /** The caller's cart, creating an empty one on first access so the endpoint never 404s. */
    @Transactional
    public CartResponse getCart(Long userId) {
        return cartMapper.toResponse(getOrCreateActiveCart(userId));
    }

    /**
     * Adds a product, or increases the quantity if it is already in the cart.
     *
     * <p>Availability is checked against the <em>cumulative</em> quantity, not just the increment:
     * adding 3 to a line that already holds 8 requires 11 available units, not 3. Getting this
     * wrong is the classic off-by-one in cart code, so it is asserted explicitly.
     *
     * @throws BusinessRuleException if the product is inactive
     * @throws ConflictException if the catalogue cannot satisfy the resulting quantity
     */
    @Transactional
    public CartResponse addItem(Long userId, AddCartItemRequest request) {
        Cart cart = getOrCreateActiveCart(userId);
        Product product = productRepository
                .findById(request.productId())
                .orElseThrow(() -> ResourceNotFoundException.of("Product", request.productId()));

        if (!product.isActive()) {
            throw new BusinessRuleException(
                    "PRODUCT_INACTIVE", "Product '%s' is no longer available".formatted(product.getName()));
        }

        int alreadyInCart = cart.findItemByProduct(product).map(CartItem::getQuantity).orElse(0);
        int resultingQuantity = alreadyInCart + request.quantity();

        if (!product.hasAvailable(resultingQuantity)) {
            throw new ConflictException(
                    "INSUFFICIENT_STOCK",
                    "Only %d units of '%s' are available; your cart would hold %d"
                            .formatted(product.getAvailableQuantity(), product.getName(), resultingQuantity));
        }

        cart.addOrIncrement(product, request.quantity());
        log.debug("User {} added {} x product {} to cart {}", userId, request.quantity(), product.getId(), cart.getId());

        return cartMapper.toResponse(cart);
    }

    /**
     * Removes a line entirely, regardless of its quantity.
     *
     * @param itemId the {@code CartItem} id, not the product id
     * @throws ResourceNotFoundException if the line is absent, or belongs to another user's cart
     */
    @Transactional
    public CartResponse removeItem(Long userId, Long itemId) {
        Cart cart = getOrCreateActiveCart(userId);

        // Scoped to the caller's own cart, so probing another user's item ids yields 404 rather
        // than 403 — it must not confirm that the id exists.
        if (!cart.removeItemById(itemId)) {
            throw ResourceNotFoundException.of("Cart item", itemId);
        }

        log.debug("User {} removed cart item {}", userId, itemId);
        return cartMapper.toResponse(cart);
    }

    /**
     * The caller's active cart as an entity, for sibling services that need to price or consume it.
     *
     * <p>Returns the managed entity rather than a DTO on purpose: Checkout must read the same
     * instance it is about to convert, and Coupon must price the live subtotal. The DTO boundary
     * lives at the controller, not between services.
     */
    @Transactional
    public Cart getOrCreateActiveCart(Long userId) {
        return cartRepository
                .findByUserIdAndStatus(userId, CartStatus.ACTIVE)
                .orElseGet(() -> createCartFor(userId));
    }

    /** Consumes the cart once checkout has turned it into an order. The next access creates a fresh one. */
    @Transactional
    public void markConverted(Cart cart) {
        cart.markConverted();
        log.debug("Cart {} converted to an order", cart.getId());
    }

    private Cart createCartFor(Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> ResourceNotFoundException.of("User", userId));
        return cartRepository.save(Cart.builder().user(user).status(CartStatus.ACTIVE).build());
    }
}
