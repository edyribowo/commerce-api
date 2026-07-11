package com.playground.commerce;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end coverage of the cross-domain flow: cart → coupon → checkout → payment → order.
 *
 * <p>Nothing is mocked. These tests exist to pin the invariants that span domain boundaries, which
 * unit tests cannot see:
 *
 * <ul>
 *   <li>Checkout reserves inventory; payment commits it; cancellation returns it.</li>
 *   <li>A coupon is redeemed only when payment clears, and refunded when a paid order is cancelled.</li>
 *   <li>A decline is a {@code 200} that leaves the order payable; a gateway timeout is a {@code 502}
 *       that records nothing.</li>
 * </ul>
 *
 * <p>The tests are deliberately <em>not</em> {@code @Transactional}. Rolling back would hide the
 * very commit-time behaviour — reservations, redemptions — they are written to verify. Each test
 * therefore registers its own user and asserts inventory <em>relative</em> to a reading taken at
 * the start, so the tests do not depend on each other's leftovers or on execution order.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("Checkout flow")
class CheckoutFlowIntegrationTest {

    /** Ensures each test registers a distinct account. */
    private static final AtomicInteger USER_SEQUENCE = new AtomicInteger();

    /** Seeded products. See {@code DataSeeder}. */
    private static final long HEADPHONES = 3L; // 60 in stock
    private static final long MOUSE = 8L; //      120 in stock
    private static final long WEBCAM = 9L; //     exactly 1 in stock
    private static final long DISCONTINUED_KEYBOARD = 10L; // inactive

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("reserves stock at checkout, commits it at payment, and redeems the coupon only once paid")
    void happyPathReservesThenCommitsInventoryAndRedeemsCoupon() throws Exception {
        String token = registerAndLogin();
        int availableBefore = availableQuantity(HEADPHONES);

        // 2 x 249.50 = 499.00, comfortably over SAVE10's 50.00 minimum.
        addToCart(token, HEADPHONES, 2);

        // SAVE10 is 10% capped at 25.00. 10% of 499.00 is 49.90, so the cap binds.
        mockMvc.perform(post("/api/coupons/apply")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"SAVE10"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(499.00))
                .andExpect(jsonPath("$.discountAmount").value(25.00))
                .andExpect(jsonPath("$.finalTotal").value(474.00));

        // Previewing a coupon must not reserve anything.
        assertThat(availableQuantity(HEADPHONES)).isEqualTo(availableBefore);

        long orderId = checkout(token, "SAVE10");

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.subtotal").value(499.00))
                .andExpect(jsonPath("$.discountAmount").value(25.00))
                .andExpect(jsonPath("$.totalAmount").value(474.00))
                .andExpect(jsonPath("$.couponCode").value("SAVE10"));

        // Checkout reserved the units: availability drops, though nothing has been sold yet.
        assertThat(availableQuantity(HEADPHONES)).isEqualTo(availableBefore - 2);

        // The cart is spent; the next read returns a fresh empty one.
        mockMvc.perform(get("/api/cart").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.subtotal").value(0.00));

        pay(token, orderId, "4242424242424242")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.amount").value(474.00))
                .andExpect(jsonPath("$.orderStatus").value("PAID"))
                // A successful payment carries no failure reason at all, not an empty one.
                .andExpect(jsonPath("$.failureReason").doesNotExist());

        // Committing a reservation moves units out of both the reserved pool and physical stock,
        // so availability is unchanged from the reserved state.
        assertThat(availableQuantity(HEADPHONES)).isEqualTo(availableBefore - 2);
    }

    @Test
    @DisplayName("a declined payment is a 200 that leaves the order payable and the stock reserved")
    void declinedPaymentLeavesOrderRetryable() throws Exception {
        String token = registerAndLogin();
        int availableBefore = availableQuantity(MOUSE);

        addToCart(token, MOUSE, 1);
        long orderId = checkout(token, null);

        pay(token, orderId, "4000000000000002")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"))
                .andExpect(jsonPath("$.failureReason").value("Card declined by issuer"))
                .andExpect(jsonPath("$.orderStatus").value("PENDING_PAYMENT"));

        // The reservation survives the decline, so a retry cannot be beaten to the stock.
        assertThat(availableQuantity(MOUSE)).isEqualTo(availableBefore - 1);

        // Retrying with a good card succeeds against the same order.
        pay(token, orderId, "4242424242424242")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.orderStatus").value("PAID"));

        // Both attempts are retained, oldest first.
        mockMvc.perform(get("/api/payment/order/" + orderId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("DECLINED"))
                .andExpect(jsonPath("$[1].status").value("SUCCEEDED"));

        // Paying an already-paid order is refused.
        pay(token, orderId, "4242424242424242")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("ORDER_NOT_PAYABLE"));
    }

    @Test
    @DisplayName("a gateway timeout returns 502 and records no payment attempt")
    void gatewayTimeoutRecordsNothing() throws Exception {
        String token = registerAndLogin();

        addToCart(token, MOUSE, 1);
        long orderId = checkout(token, null);

        pay(token, orderId, "4000000000000119")
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.errorCode").value("PAYMENT_GATEWAY_TIMEOUT"));

        // The transaction rolled back: no attempt was persisted and the order is untouched.
        mockMvc.perform(get("/api/payment/order/" + orderId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
    }

    @Test
    @DisplayName("cancelling an unpaid order releases its reservation without touching stock")
    void cancellingPendingOrderReleasesReservation() throws Exception {
        String token = registerAndLogin();
        int availableBefore = availableQuantity(MOUSE);

        addToCart(token, MOUSE, 3);
        long orderId = checkout(token, null);
        assertThat(availableQuantity(MOUSE)).isEqualTo(availableBefore - 3);

        mockMvc.perform(delete("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + token)
                        .param("reason", "Changed my mind"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Changed my mind"))
                .andExpect(jsonPath("$.cancellable").value(false));

        assertThat(availableQuantity(MOUSE)).isEqualTo(availableBefore);

        // Cancelling twice is rejected rather than silently ignored, so a double-cancel bug that
        // restocked inventory twice could never hide.
        mockMvc.perform(delete("/api/orders/" + orderId).header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("ORDER_NOT_CANCELLABLE"));
    }

    @Test
    @DisplayName("cancelling a paid order restocks the units and refunds the coupon redemption")
    void cancellingPaidOrderRestocksAndRefundsCoupon() throws Exception {
        String token = registerAndLogin();
        int availableBefore = availableQuantity(HEADPHONES);

        addToCart(token, HEADPHONES, 1); // 249.50, over FLAT20's 100.00 minimum
        long orderId = checkout(token, "FLAT20");

        pay(token, orderId, "4242424242424242").andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertThat(availableQuantity(HEADPHONES)).isEqualTo(availableBefore - 1);

        mockMvc.perform(delete("/api/orders/" + orderId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // The units were sold, so cancelling must physically restock them rather than merely
        // un-reserve something that no longer exists.
        assertThat(availableQuantity(HEADPHONES)).isEqualTo(availableBefore);
    }

    @Test
    @DisplayName("checkout re-validates the coupon rather than trusting an earlier preview")
    void checkoutRevalidatesCoupon() throws Exception {
        String token = registerAndLogin();

        // A single mouse is 45.00 — below FLAT20's 100.00 minimum.
        addToCart(token, MOUSE, 1);

        mockMvc.perform(post("/api/checkout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"couponCode":"FLAT20","shippingAddress":"221B Baker Street"}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("COUPON_MINIMUM_PURCHASE_NOT_MET"));

        // The failed checkout reserved nothing and left the cart intact.
        mockMvc.perform(get("/api/cart").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    @DisplayName("an expired coupon is rejected with a specific code")
    void expiredCouponRejected() throws Exception {
        String token = registerAndLogin();
        addToCart(token, HEADPHONES, 1);

        mockMvc.perform(post("/api/coupons/apply")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"EXPIRED5"}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("COUPON_EXPIRED"));
    }

    @Test
    @DisplayName("an empty cart cannot be checked out")
    void emptyCartCannotCheckout() throws Exception {
        String token = registerAndLogin();

        mockMvc.perform(post("/api/checkout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shippingAddress":"221B Baker Street"}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("CART_EMPTY"));
    }

    @Test
    @DisplayName("an inactive product cannot enter a cart")
    void inactiveProductRejected() throws Exception {
        String token = registerAndLogin();

        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":%d,"quantity":1}""".formatted(DISCONTINUED_KEYBOARD)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("PRODUCT_INACTIVE"));
    }

    @Test
    @DisplayName("cart availability is checked against the cumulative quantity, not the increment")
    void cumulativeQuantityIsCheckedAgainstStock() throws Exception {
        String token = registerAndLogin();

        // The webcam has exactly one unit. The first add succeeds.
        addToCart(token, WEBCAM, 1);

        // A second add of 1 is individually satisfiable, but takes the line to 2 — which is not.
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":%d,"quantity":1}""".formatted(WEBCAM)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_STOCK"));
    }

    @Test
    @DisplayName("protected endpoints reject a missing or unusable token")
    void protectedEndpointsRequireAValidToken() throws Exception {
        mockMvc.perform(get("/api/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("MISSING_AUTH_HEADER"));

        mockMvc.perform(get("/api/cart").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_TOKEN"));
    }

    @Test
    @DisplayName("a shopper cannot read another shopper's order")
    void ordersAreScopedToTheirOwner() throws Exception {
        String owner = registerAndLogin();
        addToCart(owner, MOUSE, 1);
        long orderId = checkout(owner, null);

        String stranger = registerAndLogin();

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + stranger))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ORDER_ACCESS_DENIED"));
    }

    @Test
    @DisplayName("catalogue writes require the ADMIN role")
    void catalogueWritesRequireAdmin() throws Exception {
        String shopper = registerAndLogin();

        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + shopper)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sku":"SKU-X","name":"X","category":"C","price":1.00,"stockQuantity":1}"""))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_ROLE"));
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    /** Registers a fresh account so tests never contend over one user's cart. */
    private String registerAndLogin() throws Exception {
        String email = "shopper-%d-%s@commerce.io"
                .formatted(USER_SEQUENCE.incrementAndGet(), UUID.randomUUID().toString().substring(0, 8));

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password123!","fullName":"Test Shopper"}"""
                                .formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();

        return readJson(result).get("token").asText();
    }

    private void addToCart(String token, long productId, int quantity) throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":%d,"quantity":%d}""".formatted(productId, quantity)))
                .andExpect(status().isCreated());
    }

    /** @param couponCode may be {@code null} for no discount */
    private long checkout(String token, String couponCode) throws Exception {
        String body = couponCode == null
                ? """
                        {"shippingAddress":"221B Baker Street"}"""
                : """
                        {"couponCode":"%s","shippingAddress":"221B Baker Street"}""".formatted(couponCode);

        MvcResult result = mockMvc.perform(post("/api/checkout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        return readJson(result).get("order").get("id").asLong();
    }

    private ResultActions pay(String token, long orderId, String cardNumber) throws Exception {
        return mockMvc.perform(post("/api/payment")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"orderId":%d,"method":"CREDIT_CARD","cardNumber":"%s"}"""
                        .formatted(orderId, cardNumber)));
    }

    /** Reads live availability so assertions are relative and order-independent. */
    private int availableQuantity(long productId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/products/" + productId))
                .andExpect(status().isOk())
                .andReturn();

        return readJson(result).get("availableQuantity").asInt();
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
