# Commerce API

A backend playground for **SDET automation** and **AI-assisted software quality engineering**.

This is deliberately *not* a complete e-commerce application. It is a small, realistic, and
**intentionally interdependent** backend, built so that a change in one business domain has a
traceable regression surface in the others. That property is the whole point: it makes AI-assisted
Test Impact Analysis, Smart Regression Selection, and PR Review experiments meaningful rather than
trivial.

---

## Table of Contents

- [Project Overview](#project-overview)
- [The Dependency Graph](#the-dependency-graph)
- [Architecture](#architecture)
- [Folder Structure](#folder-structure)
- [Tech Stack](#tech-stack)
- [How to Run](#how-to-run)
- [Swagger & H2 Console](#swagger--h2-console)
- [Seed Data](#seed-data)
- [Example API Requests](#example-api-requests)
- [Deterministic Payment Simulator](#deterministic-payment-simulator)
- [Design Decisions](#design-decisions)
- [Testing](#testing)
- [Future Improvements](#future-improvements)

---

## Project Overview

Seven business domains, wired together on purpose:

| Domain | Endpoints | Responsibility |
|---|---|---|
| **Authentication** | `POST /api/auth/register`, `POST /api/auth/login` | Identity; issues bearer tokens |
| **Product** | `GET /api/products`, `GET /api/products/{id}`, `GET /api/products/search`, `POST/PUT/DELETE /api/products` | Catalogue + inventory |
| **Cart** | `POST /api/cart/items`, `GET /api/cart`, `DELETE /api/cart/items/{id}` | The shopper's basket |
| **Coupon** | `POST /api/coupons/apply` | Validation, discount arithmetic, redemption accounting |
| **Checkout** | `POST /api/checkout` | Cart → pending order; reserves inventory |
| **Payment** | `POST /api/payment` | Charges an order; commits inventory; redeems the coupon |
| **Order** | `GET /api/orders`, `GET /api/orders/{id}`, `DELETE /api/orders/{id}` | History and cancellation |

---

## The Dependency Graph

These are **compile-time dependencies**, recoverable by static analysis — not merely conceptual ones.

```
   Checkout ─┬─▶ Cart ──▶ Product
             ├─▶ Coupon
             ├─▶ Inventory
             └─▶ Order ──┬─▶ Inventory
                         └─▶ Coupon

   Payment  ─┬─▶ Order
             ├─▶ Inventory   (commits the reservation)
             └─▶ Coupon      (redeems it)

   Auth      (leaf — everything authenticated depends on it)
```

### Why this matters

Inverted, the graph tells you which domains a change can break. This is the ground truth an AI Test
Impact Analysis agent should be able to derive:

| If this changes… | …these domains are affected | Because |
|---|---|---|
| `service/coupon/CouponService.java` | Coupon, **Checkout**, **Payment** | Checkout prices orders with it; Payment redeems through it |
| `service/checkout/CheckoutService.java` | Checkout, **Payment**, **Order** | It produces the order that Payment reads and charges |
| `service/product/InventoryService.java` | Product, **Checkout**, **Payment**, **Order** | All three drive its reserve/commit/release transitions |
| `service/auth/AuthService.java` | **Everything** | Every protected endpoint depends on the identity it establishes |
| `entity/product/Product.java` | Product, **Cart**, **Checkout**, **Payment**, **Order** | The inventory invariant lives on the entity |
| `controller/**` | That domain only | Controllers are thin: bind, delegate, choose a status code |

The last two rows are the interesting ones. A naive "run the tests whose filename matches the changed
file" strategy gets `CouponService` badly wrong — it would skip every payment test — and
over-selects on controllers. The graph is what closes that gap.

**`InventoryService` is the highest-risk file in the repository.** Three domains drive it, and its
failure mode is silent inventory corruption rather than an exception.

---

## Architecture

Clean layered architecture, with a **domain sub-package inside every layer**:

```
service/coupon/CouponService.java
   │      │         └─ the class
   │      └─ the business domain
   └─ the architectural layer
```

Every file path therefore encodes both its layer and its domain, which is the cleanest possible input
for automated impact analysis. Dependencies point strictly downward:

```
Controller  →  Service  →  Repository  →  Entity
     │            │                          ▲
     └── DTO      └── Mapper ────────────────┘
```

**Rules enforced throughout:**

- **Constructor injection only** — via Lombok's `@RequiredArgsConstructor` on `final` fields. No
  field injection, so every dependency is visible and every class is unit-testable without Spring.
- **Entities never cross the controller boundary.** Requests and responses are `record` DTOs.
- **One global exception handler.** Nothing else builds an error body.
- **Business logic lives in services and entities**, never in controllers or repositories.
- **Time is injected** as a `Clock` bean, never read from `Instant.now()`. Expiry is testable without
  sleeping.

---

## Folder Structure

```
src/main/java/com/playground/commerce/
├── CommerceApiApplication.java
│
├── config/
│   ├── ClockConfig.java              # injectable Clock, overridable in tests
│   ├── CommerceProperties.java       # type-safe commerce.* config binding
│   ├── DataSeeder.java               # CommandLineRunner seed data
│   ├── JpaConfig.java                # auditing
│   ├── OpenApiConfig.java            # Swagger + bearer scheme
│   ├── PasswordConfig.java           # BCrypt
│   ├── WebMvcConfig.java
│   └── security/
│       ├── AuthInterceptor.java      # enforces @RequireAuth
│       ├── AuthenticatedUser.java
│       ├── CurrentUser.java          # @CurrentUser parameter annotation
│       ├── CurrentUserArgumentResolver.java
│       ├── CurrentUserContext.java
│       └── RequireAuth.java          # @RequireAuth(Role.ADMIN)
│
├── common/
│   ├── dto/          ErrorResponse, PageResponse
│   ├── exception/    ApiException hierarchy + GlobalExceptionHandler
│   └── util/         MoneyUtils, LuhnValidator
│
├── controller/       auth/ product/ cart/ coupon/ checkout/ payment/ order/
├── dto/              auth/ product/ cart/ coupon/ checkout/ payment/ order/
├── entity/           BaseEntity + user/ product/ cart/ coupon/ order/ payment/
├── mapper/           user/ product/ cart/ coupon/ order/ payment/
├── repository/       user/ product/ cart/ coupon/ order/ payment/
└── service/
    ├── auth/         AuthService, TokenService
    ├── cart/         CartService
    ├── checkout/     CheckoutService
    ├── coupon/       CouponService, AppliedCoupon
    ├── order/        OrderService, OrderNumberGenerator
    ├── payment/      PaymentService, PaymentGatewaySimulator
    └── product/      ProductService, InventoryService
```

---

## Tech Stack

| | |
|---|---|
| Language | Java 25 |
| Framework | Spring Boot 3.5.6 |
| Build | Maven |
| Web | Spring Web (MVC) |
| Validation | Spring Validation (Jakarta Bean Validation) |
| Persistence | Spring Data JPA / Hibernate |
| Database | H2 (in-memory) |
| Boilerplate | Lombok |
| API Docs | Springdoc OpenAPI 2.8.x |
| Testing | JUnit 5, AssertJ, Mockito, MockMvc |
| Password hashing | `spring-security-crypto` (BCrypt) |

> **A note on Java:** the original spec asked for Java 21. Only JDK 25 was installed, so the build
> targets 25. To move to 21, set `<java.version>21</java.version>` in `pom.xml` — nothing in the
> source uses a post-21 language feature.

> **A note on Spring Security:** it is *not* used. Only `spring-security-crypto` is on the classpath,
> for BCrypt. Authentication is a ~60-line interceptor, so the whole mechanism is readable in one
> sitting.

---

## How to Run

**Requirements:** JDK 25 and Maven 3.9+.

```bash
# Run
mvn spring-boot:run

# Test
mvn test

# Package and run the jar
mvn clean package
java -jar target/commerce-api-0.0.1-SNAPSHOT.jar
```

The API starts on **http://localhost:8081**.

### Why 8081 and not 8080?

Jenkins uses 8080, and it is in the roadmap for this project. On macOS the two can bind that port
*simultaneously* — Jenkins on IPv4 `127.0.0.1`, embedded Tomcat on the IPv6 wildcard — so instead
of a clean "port already in use" error, `localhost:8080` silently resolves to whichever stack your
browser tries first, and Jenkins appears to have vanished. Running on 8081 avoids the whole trap.

Override the port when you need to:

```bash
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=9090
SERVER_PORT=9090 java -jar target/commerce-api-0.0.1-SNAPSHOT.jar
```

---

## Swagger & H2 Console

| | |
|---|---|
| **Swagger UI** | http://localhost:8081/swagger-ui/index.html |
| **OpenAPI JSON** | http://localhost:8081/v3/api-docs |
| **H2 Console** | http://localhost:8081/h2-console |

**H2 connection settings** (type the JDBC URL exactly; the console's default is different):

```
JDBC URL:  jdbc:h2:mem:commercedb
User:      sa
Password:  (leave blank)
```

**To call protected endpoints from Swagger:** `POST /api/auth/login`, copy the `token`, click
**Authorize** at the top right, and paste it.

---

## Seed Data

Loaded on startup by `DataSeeder` (a `CommandLineRunner`). Disable with `commerce.seed.enabled=false`.

**Users**

| Email | Password | Role |
|---|---|---|
| `demo@commerce.io` | `Password123!` | `USER` |
| `admin@commerce.io` | `Admin123!` | `ADMIN` |

> The spec asked for one demo user. A second, admin account is seeded because a single role cannot
> exercise the `403` paths on the catalogue write endpoints.

**Products** — 10, across `Electronics`, `Furniture`, and `Accessories`. Two are deliberate fixtures:

- `SKU-CAM-009` (id 9) has **exactly one unit**, so the "last item in stock" race is reachable with
  no setup.
- `SKU-KEY-010` (id 10) is **inactive**, giving `PRODUCT_INACTIVE` a stable target.

**Coupons** — 3, one per interesting shape:

| Code | Type | Rule |
|---|---|---|
| `SAVE10` | Percentage | 10% off over 50.00, **capped at 25.00**, 100 uses |
| `FLAT20` | Fixed | 20.00 off over 100.00, unlimited uses |
| `EXPIRED5` | Percentage | **Already expired** — always fails with `COUPON_EXPIRED` |

---

## Example API Requests

### 1. Log in

```bash
curl -X POST http://localhost:8081/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"demo@commerce.io","password":"Password123!"}'
```

```json
{
  "token": "7e32258995e7...",
  "tokenType": "Bearer",
  "expiresAt": "2026-07-10T10:04:37Z",
  "user": { "id": 1, "email": "demo@commerce.io", "fullName": "Demo Shopper", "role": "USER" }
}
```

```bash
TOKEN="<paste the token>"
```

### 2. Search the catalogue

```bash
curl "http://localhost:8081/api/products/search?keyword=lap&minPrice=100&maxPrice=2000"
```

All filters are optional. `minPrice > maxPrice` returns `422 INVALID_PRICE_RANGE` rather than an
empty page that looks like "no results".

### 3. Add to cart

```bash
curl -X POST http://localhost:8081/api/cart/items \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"productId":1,"quantity":1}'
```

Adding to a cart **reserves no stock**. Two shoppers can hold the last unit at once; the second to
check out loses. That race is intentional.

### 4. Preview a coupon

```bash
curl -X POST http://localhost:8081/api/coupons/apply \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"code":"SAVE10"}'
```

```json
{
  "code": "SAVE10", "discountType": "PERCENTAGE", "discountValue": 10.00,
  "subtotal": 1299.99, "discountAmount": 25.00, "finalTotal": 1274.99
}
```

Note `25.00`, not `129.99` — the cap binds. This **consumes nothing and persists nothing**, and a
successful preview is *not* a promise: checkout re-validates independently.

### 5. Check out

```bash
curl -X POST http://localhost:8081/api/checkout \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"couponCode":"SAVE10","shippingAddress":"221B Baker Street, London"}'
```

Creates a `PENDING_PAYMENT` order and **reserves inventory**. The cart is consumed. No coupon
redemption is spent yet.

### 6. Pay

```bash
curl -X POST http://localhost:8081/api/payment \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"orderId":1,"method":"CREDIT_CARD","cardNumber":"4242424242424242"}'
```

```json
{ "transactionReference": "TXN-A1B2C3D4E5F6", "status": "SUCCEEDED",
  "amount": 1274.99, "orderStatus": "PAID" }
```

### 7. Cancel

```bash
curl -X DELETE "http://localhost:8081/api/orders/1?reason=Changed%20my%20mind" \
  -H "Authorization: Bearer $TOKEN"
```

Cancelling is **not** a delete. The consequence depends on the prior state:

- `PENDING_PAYMENT` → **releases** the reservation. On-hand stock never moved.
- `PAID` → **restocks** the sold units *and* refunds the coupon redemption.

---

## Deterministic Payment Simulator

`PaymentGatewaySimulator` has **no randomness and no network call**. The outcome is a pure function of
the card number, so a test asks for a decline by number and never has to mock, retry, or tolerate
flake. All numbers below are Luhn-valid.

| Card number | Outcome | HTTP |
|---|---|---|
| `4242424242424242` | Succeeds *(as does any other Luhn-valid number)* | `200` `SUCCEEDED` |
| `4000000000000002` | Declined — card declined by issuer | `200` `DECLINED` |
| `4000000000009995` | Declined — insufficient funds | `200` `DECLINED` |
| `4000000000000119` | **Gateway timeout** | `502` |
| `1234567890123456` | Fails the Luhn checksum | `422 INVALID_CARD_NUMBER` |

**A decline is a `200`, not an error.** The request was processed correctly and produced a durable
record; the *charge* failed, not the API call. Branch on `status`.

A **timeout is a `502`** and the transaction rolls back — no payment row, no state change, nothing to
reconcile, safe to retry. This is why `PaymentStatus` has no `FAILED` member: a timeout produces no
payment to give a status to. That distinction is the intended target of self-healing and retry
experiments.

Non-card methods bypass the card rules: `BANK_TRANSFER` always succeeds, and `WALLET` declines above
`5000.00`.

---

## Design Decisions

### Errors carry a stable `errorCode`

Every failure returns the same shape. **Assert on `errorCode`, never on `message`** — messages get
reworded, codes do not.

```json
{
  "timestamp": "2026-07-10T08:05:42.904Z",
  "status": 422,
  "errorCode": "COUPON_EXPIRED",
  "message": "Coupon 'EXPIRED5' expired on 2026-07-09T08:04:37Z",
  "path": "/api/coupons/apply"
}
```

`400` malformed · `401` unauthenticated · `403` forbidden · `404` missing · `409` state conflict ·
`422` valid request rejected by a domain rule · `502` gateway unreachable.

### Inventory is `stock` − `reserved`

The transitions live **on the `Product` entity**, not in a service, so no caller can drive
availability negative:

| Transition | Trigger | `stock` | `reserved` | `available` |
|---|---|---|---|---|
| `reserve` | Checkout | — | ↑ | ↓ |
| `commitReservation` | Payment succeeds | ↓ | ↓ | — |
| `release` | Unpaid order cancelled | — | ↓ | ↑ |
| `restock` | **Paid** order cancelled | ↑ | — | ↑ |

`InventoryService` takes a **pessimistic row lock** before reading quantities — a `@Version` check
alone would only catch the conflict at flush time, after the business decision was already made — and
always locks rows in **ascending product-id order**, so concurrent multi-item checkouts queue rather
than deadlock.

### A coupon is redeemed only when payment clears

Not at preview, not at checkout. Abandoning a checkout must not burn a limited-use code. Cancelling a
paid order refunds the redemption.

`CouponService` also runs its rules in a **deliberate order**. A coupon that is both expired *and*
below its minimum purchase reports `COUPON_EXPIRED`, because that is the failure the shopper cannot
fix by adding items. Reordering those checks changes the API contract and will break a test — as it
should.

### Prices are snapshotted

`CartItem.unitPrice` is copied when the item enters the cart; `OrderItem` copies the product's name,
SKU, and price at checkout. A catalogue edit cannot silently re-price a cart, and renaming a product
cannot rewrite purchase history. `CartResponse` surfaces `priceChanged` so a client can notice.

### Money is `BigDecimal`, scale 2, `HALF_UP`

All of it routed through `MoneyUtils`, so a rounding bug can only live in one file.

### Auth is an interceptor, not a filter chain

`@RequireAuth` is declared **on the handler**, so a route can be renamed without silently losing its
protection, and reading the controller tells you who may call it. `AuthInterceptor` always clears its
`ThreadLocal` in `afterCompletion` — leaving an identity bound would hand it to whoever the pooled
thread serves next.

Login returns the same `INVALID_CREDENTIALS` code for an unknown email and for a wrong password, so
the endpoint cannot be used to enumerate accounts.

### `DELETE /api/products/{id}` is a soft delete

It deactivates. A hard delete would orphan the `OrderItem` rows that reference the product and destroy
purchase history.

---

## Testing

```bash
mvn test
```

73 tests. Nothing sleeps, nothing is random, nothing reaches the network.

| Suite | What it pins |
|---|---|
| `CouponTest` | Discount arithmetic — both clamps, `HALF_UP` rounding, validity-window boundaries |
| `ProductInventoryTest` | The inventory invariant across every transition |
| `OrderStatusTest` | The state machine, asserting the **exhaustive complement** of legal transitions |
| `LuhnValidatorTest` | Checksum and format gate |
| `CouponServiceTest` | Validation rules and their **ordering**, with a fixed `Clock` |
| `CheckoutFlowIntegrationTest` | Cross-domain invariants: reserve → commit → restock, redeem → refund, decline vs. timeout, ownership scoping |

The integration test is deliberately **not** `@Transactional`: rolling back would hide the very
commit-time behaviour it exists to verify. Each test registers its own user and asserts inventory
*relative* to a starting reading, so no test depends on another's leftovers or on execution order.

---

## Future Improvements

Extension points, roughly in the order they get interesting:

- **AI Test Impact Analysis** — parse the compile-time call graph, map a changed file to its affected
  domains, and check the prediction against the table in
  [The Dependency Graph](#the-dependency-graph).
- **Smart Regression Selection** — run only the suites the graph selects; measure what a
  filename-matching baseline would have missed. `CouponService` is the case that breaks the baseline.
- **AI PR Review** — the codebase is dense with deliberate invariants (the double clamp, the
  release-vs-restock asymmetry, the rule ordering) that a reviewer agent should learn to defend.
- **AI Risk Analysis** — `InventoryService` and `MoneyUtils` should score highest: most depended upon,
  and both fail silently.
- **AI Root Cause Analysis** — the append-only `payments` table and the decline-vs-timeout distinction
  give an agent real evidence to reason over.
- **AI Self-Healing** — the `4000000000000119` timeout card is a reproducible, transient failure that
  a retry policy can be built and validated against.
- **Mutation testing** (PIT) — `MoneyUtils`, `LuhnValidator`, `Coupon.calculateDiscount`, and
  `OrderStatus` are pure and exhaustively testable; a mutation score there is a meaningful signal.
- **Jenkins CI/CD** — the build is a single `mvn verify`, with no external services and no network
  calls in the test path.
- **Concurrency tests** — `SKU-CAM-009` has one unit and the pessimistic lock is in place; a
  two-thread checkout race is ready to be written.
- **Testcontainers + PostgreSQL** — H2 is fine for the domain logic, but `SELECT ... FOR UPDATE`
  semantics differ, and the locking behaviour deserves a real database.
