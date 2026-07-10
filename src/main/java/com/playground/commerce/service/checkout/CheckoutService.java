package com.playground.commerce.service.checkout;

import com.playground.commerce.common.exception.BusinessRuleException;
import com.playground.commerce.common.exception.ConflictException;
import com.playground.commerce.common.exception.ResourceNotFoundException;
import com.playground.commerce.dto.checkout.CheckoutRequest;
import com.playground.commerce.dto.checkout.CheckoutResponse;
import com.playground.commerce.entity.cart.Cart;
import com.playground.commerce.entity.cart.CartItem;
import com.playground.commerce.entity.order.Order;
import com.playground.commerce.entity.product.Product;
import com.playground.commerce.entity.user.User;
import com.playground.commerce.mapper.order.OrderMapper;
import com.playground.commerce.repository.user.UserRepository;
import com.playground.commerce.service.cart.CartService;
import com.playground.commerce.service.coupon.AppliedCoupon;
import com.playground.commerce.service.coupon.CouponService;
import com.playground.commerce.service.order.OrderService;
import com.playground.commerce.service.product.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Turns a cart into an order awaiting payment.
 *
 * <h2>Domain: Checkout</h2>
 * The most connected service in the application. It depends on <strong>four</strong> other domains:
 * <pre>
 *   Checkout ─┬─▶ Cart       (the source of truth for what is being bought)
 *             ├─▶ Coupon     (re-validated here, never trusted from a preview)
 *             ├─▶ Inventory  (reserves the units)
 *             └─▶ Order      (persists the result)
 * </pre>
 * A change to any one of them can break checkout, and a change to checkout can break payment,
 * which reads the order it produced. This is the fan-in/fan-out shape that makes naive
 * "run the tests for the file that changed" regression selection fail.
 *
 * <h2>Atomicity</h2>
 * The whole method is one transaction. If inventory reservation fails on the third of five lines,
 * the order row, the cart conversion, and the first two reservations all roll back. There is no
 * state in which an order exists without its reservation, which is exactly the invariant
 * {@link #checkout} must never violate.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CheckoutService {

    private final CartService cartService;
    private final CouponService couponService;
    private final InventoryService inventoryService;
    private final OrderService orderService;
    private final UserRepository userRepository;
    private final OrderMapper orderMapper;

    /**
     * Validates the cart, prices it, applies any coupon, reserves stock, and creates the order.
     *
     * <p>The coupon is re-validated against the <em>current</em> subtotal even if the client already
     * previewed it through {@code POST /api/coupons/apply}. Between the preview and this call the
     * cart may have shrunk below the minimum purchase, or the coupon may have expired or been
     * exhausted by another shopper. Trusting the preview would let an invalid discount reach an
     * order — a bug worth a regression test in its own right.
     *
     * <p>No redemption is consumed here. A coupon is only spent when payment succeeds, so an
     * abandoned checkout does not burn a limited-use code.
     *
     * @throws BusinessRuleException if the cart is empty or a line has become unbuyable
     * @throws ConflictException if stock is no longer sufficient
     */
    @Transactional
    public CheckoutResponse checkout(Long userId, CheckoutRequest request) {
        Cart cart = cartService.getOrCreateActiveCart(userId);

        validateCartIsCheckoutable(cart);

        BigDecimal subtotal = cart.getSubtotal();

        // Re-validated, not trusted. Null when the request carried no coupon.
        AppliedCoupon appliedCoupon =
                request.hasCoupon() ? couponService.applyToSubtotal(request.couponCode(), subtotal) : null;

        User user = userRepository.findById(userId).orElseThrow(() -> ResourceNotFoundException.of("User", userId));

        Order order = orderService.createPendingOrder(user, cart, appliedCoupon, request.shippingAddress());

        // Reserve only after the order exists, so the reservation always has an owner to release it.
        // Throws ConflictException on insufficient stock, rolling the whole checkout back.
        inventoryService.reserveForOrder(order);

        // The cart is spent. The shopper's next GET /api/cart returns a fresh, empty one.
        cartService.markConverted(cart);

        log.info(
                "Checkout complete for user {}: order {} subtotal={} discount={} total={}",
                userId,
                order.getOrderNumber(),
                order.getSubtotal(),
                order.getDiscountAmount(),
                order.getTotalAmount());

        return CheckoutResponse.of(orderMapper.toResponse(order));
    }

    /**
     * Rejects a cart that cannot become an order.
     *
     * <p>Checked before any coupon lookup, so an empty cart reports {@code CART_EMPTY} rather than
     * a confusing {@code COUPON_MINIMUM_PURCHASE_NOT_MET} against a subtotal of zero.
     *
     * <p>Product availability is verified again here even though {@code InventoryService} will
     * re-check it under a row lock. This pass produces a precise, per-product error message; the
     * locked pass is the one that actually guarantees correctness. The duplication is intentional:
     * remove this and the shopper gets a correct but unhelpful failure.
     */
    private void validateCartIsCheckoutable(Cart cart) {
        if (cart.isEmpty()) {
            throw new BusinessRuleException("CART_EMPTY", "Cannot check out an empty cart");
        }

        for (CartItem item : cart.getItems()) {
            Product product = item.getProduct();

            if (!product.isActive()) {
                throw new BusinessRuleException(
                        "PRODUCT_INACTIVE",
                        "'%s' is no longer available; remove it from your cart".formatted(product.getName()));
            }

            if (!product.hasAvailable(item.getQuantity())) {
                throw new ConflictException(
                        "INSUFFICIENT_STOCK",
                        "Only %d units of '%s' remain, your cart holds %d"
                                .formatted(product.getAvailableQuantity(), product.getName(), item.getQuantity()));
            }
        }
    }
}
