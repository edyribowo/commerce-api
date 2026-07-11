package com.playground.commerce.config;

import com.playground.commerce.entity.coupon.Coupon;
import com.playground.commerce.entity.coupon.DiscountType;
import com.playground.commerce.entity.product.Product;
import com.playground.commerce.entity.user.Role;
import com.playground.commerce.entity.user.User;
import com.playground.commerce.repository.coupon.CouponRepository;
import com.playground.commerce.repository.product.ProductRepository;
import com.playground.commerce.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Populates the in-memory database on startup.
 *
 * <h2>Seed data is test fixture data</h2>
 * These rows are the fixed point every future API test, regression suite, and AI experiment starts
 * from. They are chosen so that each one exercises a distinct code path rather than merely existing:
 *
 * <ul>
 *   <li>Two accounts, because a single one cannot exercise a {@code 403}. The demo shopper is a
 *       {@code USER}; an {@code ADMIN} exists so the catalogue write endpoints are reachable.</li>
 *   <li>Ten products spanning three categories and several price points, so catalogue search has
 *       something to filter. One is deliberately low on stock and one is already inactive.</li>
 *   <li>Three coupons covering percentage-with-cap, fixed-amount, and already-expired.</li>
 * </ul>
 *
 * <p>Guarded by {@code commerce.seed.enabled} so a test can start from an empty database, and
 * idempotent regardless: if a demo user already exists, seeding is skipped rather than duplicated.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "commerce.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    public static final String DEMO_EMAIL = "demo@commerce.io";
    public static final String DEMO_PASSWORD = "Password123!";
    public static final String ADMIN_EMAIL = "admin@commerce.io";
    public static final String ADMIN_PASSWORD = "Admin123!";

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final CouponRepository couponRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    /** Injected through the constructor: {@code lombok.config} copies {@code @Value} onto the parameter. */
    @Value("${server.port}")
    private final String serverPort;

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.existsByEmailIgnoreCase(DEMO_EMAIL)) {
            log.info("Seed data already present; skipping");
            return;
        }

        seedUsers();
        seedProducts();
        seedCoupons();

        // The port is read back from configuration rather than hard-coded, so the banner keeps
        // telling the truth when the app is moved off its default port.
        String base = "http://localhost:" + serverPort;

        log.info(
                """

                ┌───────────────────────────────────────────────────────────────┐
                │  Commerce API is seeded and ready                             │
                ├───────────────────────────────────────────────────────────────┤
                │  Swagger UI   {}/swagger-ui/index.html
                │  OpenAPI      {}/v3/api-docs
                │  H2 Console   {}/h2-console
                │               JDBC URL: jdbc:h2:mem:commercedb   User: sa
                ├───────────────────────────────────────────────────────────────┤
                │  Shopper   demo@commerce.io  / Password123!                   │
                │  Admin     admin@commerce.io / Admin123!                      │
                └───────────────────────────────────────────────────────────────┘
                """,
                base,
                base,
                base);
    }

    private void seedUsers() {
        userRepository.saveAll(List.of(
                User.builder()
                        .email(DEMO_EMAIL)
                        .passwordHash(passwordEncoder.encode(DEMO_PASSWORD))
                        .fullName("Demo Shopper")
                        .role(Role.USER)
                        .active(true)
                        .build(),
                User.builder()
                        .email(ADMIN_EMAIL)
                        .passwordHash(passwordEncoder.encode(ADMIN_PASSWORD))
                        .fullName("Catalogue Admin")
                        .role(Role.ADMIN)
                        .active(true)
                        .build()));

        log.info("Seeded 2 users");
    }

    /**
     * Ten products across Electronics, Furniture, and Accessories.
     *
     * <p>{@code SKU-CAM-009} carries a single unit so the "last item in stock" race is reachable
     * without any setup, and {@code SKU-KEY-010} is inactive so the {@code PRODUCT_INACTIVE} path
     * can be hit against a stable id.
     */
    private void seedProducts() {
        productRepository.saveAll(List.of(
                product("SKU-LAPTOP-001", "Aurora 14 Laptop", "14-inch ultrabook, 16GB RAM, 512GB SSD", "Electronics", "1299.99", 25),
                product("SKU-PHONE-002", "Nimbus 5G Phone", "6.1-inch OLED, 128GB storage", "Electronics", "799.00", 40),
                product("SKU-HEAD-003", "Echo Noise-Cancelling Headphones", "Over-ear, 30-hour battery", "Electronics", "249.50", 60),
                product("SKU-MON-004", "Clarity 27\" 4K Monitor", "27-inch IPS, USB-C single-cable", "Electronics", "449.00", 18),
                product("SKU-DESK-005", "Standing Desk (Oak)", "Electric height-adjustable, 140x70cm", "Furniture", "599.00", 12),
                product("SKU-CHAIR-006", "Ergonomic Task Chair", "Lumbar support, breathable mesh", "Furniture", "329.99", 30),
                product("SKU-LAMP-007", "Halo Desk Lamp", "Dimmable LED with wireless charging base", "Furniture", "89.90", 75),
                product("SKU-MOUSE-008", "Glide Wireless Mouse", "Silent click, 6 programmable buttons", "Accessories", "45.00", 120),
                // Exactly one unit: makes the concurrent-checkout race reachable with no setup.
                product("SKU-CAM-009", "Vista 4K Webcam", "Auto-framing with dual microphones", "Accessories", "129.00", 1),
                // Seeded inactive: gives PRODUCT_INACTIVE a stable target.
                inactiveProduct("SKU-KEY-010", "Retro Mechanical Keyboard", "Discontinued line", "Accessories", "159.00", 8)));

        log.info("Seeded 10 products");
    }

    /**
     * Three coupons, one per interesting shape.
     *
     * <p>{@code EXPIRED5} is seeded already expired on purpose. A negative test needs a coupon that
     * is guaranteed to fail validation, and manufacturing one at test time would mean writing past
     * timestamps into the database — which is exactly the kind of fixture setup that rots.
     */
    private void seedCoupons() {
        Instant now = clock.instant();

        couponRepository.saveAll(List.of(
                // Percentage with a cap: on a 1000.00 cart this gives 25.00, not 100.00.
                Coupon.builder()
                        .code("SAVE10")
                        .description("10% off orders over 50, capped at 25")
                        .discountType(DiscountType.PERCENTAGE)
                        .discountValue(new BigDecimal("10.00"))
                        .minPurchaseAmount(new BigDecimal("50.00"))
                        .maxDiscountAmount(new BigDecimal("25.00"))
                        .validFrom(now.minus(Duration.ofDays(7)))
                        .validUntil(now.plus(Duration.ofDays(365)))
                        .usageLimit(100)
                        .timesUsed(0)
                        .active(true)
                        .build(),

                // Fixed amount, uncapped, unlimited uses.
                Coupon.builder()
                        .code("FLAT20")
                        .description("20 off orders over 100")
                        .discountType(DiscountType.FIXED_AMOUNT)
                        .discountValue(new BigDecimal("20.00"))
                        .minPurchaseAmount(new BigDecimal("100.00"))
                        .validFrom(now.minus(Duration.ofDays(30)))
                        .validUntil(now.plus(Duration.ofDays(365)))
                        .usageLimit(null)
                        .timesUsed(0)
                        .active(true)
                        .build(),

                // Expired yesterday. Always fails with COUPON_EXPIRED.
                Coupon.builder()
                        .code("EXPIRED5")
                        .description("5% off — expired, for negative testing")
                        .discountType(DiscountType.PERCENTAGE)
                        .discountValue(new BigDecimal("5.00"))
                        .minPurchaseAmount(BigDecimal.ZERO)
                        .validFrom(now.minus(Duration.ofDays(30)))
                        .validUntil(now.minus(Duration.ofDays(1)))
                        .usageLimit(50)
                        .timesUsed(0)
                        .active(true)
                        .build()));

        log.info("Seeded 3 coupons");
    }

    private Product product(String sku, String name, String description, String category, String price, int stock) {
        return buildProduct(sku, name, description, category, price, stock, true);
    }

    private Product inactiveProduct(
            String sku, String name, String description, String category, String price, int stock) {
        return buildProduct(sku, name, description, category, price, stock, false);
    }

    private Product buildProduct(
            String sku, String name, String description, String category, String price, int stock, boolean active) {
        return Product.builder()
                .sku(sku)
                .name(name)
                .description(description)
                .category(category)
                .price(new BigDecimal(price))
                .stockQuantity(stock)
                .reservedQuantity(0)
                .active(active)
                .build();
    }
}
