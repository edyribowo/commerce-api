# Test Cases — User Login

**Feature:** Authentication
**Endpoint:** `POST /api/auth/login`
**Module:** `service/auth/AuthService.java` · `controller/auth/AuthController.java` · `dto/auth/LoginRequest.java`
**Author:** SDET
**Last updated:** 2026-07-10

---

## 1. Scope

Covers the login endpoint **only**. Registration, token expiry/revocation, and the behaviour of
downstream protected endpoints are out of scope except where a login case must assert that the
issued token is usable.

**Every expected result below was executed against a running instance**, not inferred from the
source. Two defects were found; see [§7 Defects](#7-defects-found).

---

## 2. Endpoint Contract

| | |
|---|---|
| Method | `POST` |
| Path | `/api/auth/login` |
| Auth | **None** — public endpoint |
| Content-Type | `application/json` (**required** — see DEF-001) |
| Success | `200 OK` |

**Request**

```json
{ "email": "demo@commerce.io", "password": "Password123!" }
```

| Field | Type | Constraint |
|---|---|---|
| `email` | string | `@NotBlank`. **No format validation** — an unknown format is treated as an unknown account, not a validation error |
| `password` | string | `@NotBlank`. **No length or pattern rule** — enforcing the registration policy here would lock out older accounts and leak the policy to attackers |

**Success response (`200`)**

```json
{
  "token": "7e32258995e7...",
  "tokenType": "Bearer",
  "expiresAt": "2026-07-10T10:47:00.296200Z",
  "user": { "id": 1, "email": "demo@commerce.io", "fullName": "Demo Shopper", "role": "USER", "createdAt": "..." }
}
```

**Error response** — uniform shape from `GlobalExceptionHandler`:

```json
{ "timestamp": "...", "status": 401, "errorCode": "INVALID_CREDENTIALS",
  "message": "Email or password is incorrect", "path": "/api/auth/login" }
```

> **Assert on `errorCode`, never on `message`.** Codes are a stable contract; messages get reworded.

---

## 3. Pre-conditions

1. The application is running (`mvn spring-boot:run`) on `http://localhost:8081`.
2. `commerce.seed.enabled=true` (the default), so `DataSeeder` has created the accounts below.
3. The H2 database is in-memory and re-seeds on every restart — no test in this suite mutates
   login state, so **all cases are independent and order-agnostic**.

---

## 4. Test Data

| Alias | Email | Password | Role | Active |
|---|---|---|---|---|
| `SHOPPER` | `demo@commerce.io` | `Password123!` | `USER` | yes |
| `ADMIN` | `admin@commerce.io` | `Admin123!` | `ADMIN` | yes |
| `UNKNOWN` | `ghost@commerce.io` | *(any)* | — | — |

> There is **no seeded inactive account**, so `TC-AUTH-LOGIN-021` requires setup. See §6.

---

## 5. Test Cases

### 5.1 Summary Matrix

| ID | Title | Type | Expected |
|---|---|---|---|
| TC-AUTH-LOGIN-001 | Login with valid USER credentials | Positive | `200` + token |
| TC-AUTH-LOGIN-002 | Login with valid ADMIN credentials | Positive | `200` + `role: ADMIN` |
| TC-AUTH-LOGIN-003 | Issued token is usable on a protected endpoint | Positive | `200` |
| TC-AUTH-LOGIN-004 | Response never exposes the password hash | Security | no password field |
| TC-AUTH-LOGIN-005 | Token is 64-char hex and unique per login | Positive | tokens differ |
| TC-AUTH-LOGIN-006 | `expiresAt` is 2 hours ahead | Positive | ≈ now + 2h |
| TC-AUTH-LOGIN-007 | Re-login does not invalidate the earlier token | Positive | old token still `200` |
| TC-AUTH-LOGIN-008 | Email is case-insensitive | Edge | `200` |
| TC-AUTH-LOGIN-009 | Surrounding whitespace in email is trimmed | Edge | `200` |
| TC-AUTH-LOGIN-010 | Unknown extra JSON fields are ignored | Edge | `200` |
| TC-AUTH-LOGIN-011 | Wrong password | Negative | `401 INVALID_CREDENTIALS` |
| TC-AUTH-LOGIN-012 | Unknown email | Negative | `401 INVALID_CREDENTIALS` |
| TC-AUTH-LOGIN-013 | Wrong-password and unknown-email are indistinguishable | Security | identical `errorCode` |
| TC-AUTH-LOGIN-014 | Password is case-sensitive | Negative | `401` |
| TC-AUTH-LOGIN-015 | Password whitespace is **not** trimmed | Edge | `401` |
| TC-AUTH-LOGIN-016 | Blank email | Negative | `400 VALIDATION_FAILED` |
| TC-AUTH-LOGIN-017 | Blank password | Negative | `400 VALIDATION_FAILED` |
| TC-AUTH-LOGIN-018 | Both fields absent | Negative | `400` + 2 field errors |
| TC-AUTH-LOGIN-019 | Explicit `null` values | Negative | `400` + 2 field errors |
| TC-AUTH-LOGIN-020 | Malformed / absent JSON body | Negative | `400 MALFORMED_REQUEST_BODY` |
| TC-AUTH-LOGIN-021 | Disabled account | Negative | `401 ACCOUNT_DISABLED` |
| TC-AUTH-LOGIN-022 | Malformed email string | Edge | `401`, not `400` |
| TC-AUTH-LOGIN-023 | SQL injection in email | Security | `401`, no error leak |
| TC-AUTH-LOGIN-024 | Oversized password (5000 chars) | Boundary | `401`, no crash |
| TC-AUTH-LOGIN-025 | Wrong HTTP method | Negative | `405 METHOD_NOT_ALLOWED` |
| TC-AUTH-LOGIN-026 | Missing `Content-Type` | Negative | ❌ **`500` — see DEF-001** |
| TC-AUTH-LOGIN-027 | Unsupported `Content-Type` | Negative | ❌ **`500` — see DEF-001** |
| TC-AUTH-LOGIN-028 | Repeated failed logins are not throttled | Security | ⚠️ **no lockout — DEF-002** |

---

### 5.2 Detailed Cases

---

#### TC-AUTH-LOGIN-001 — Login with valid USER credentials
**Type:** Positive · **Priority:** Critical

**Pre-conditions:** `SHOPPER` exists and is active.

**Steps**
1. Send `POST /api/auth/login` with `Content-Type: application/json`.
2. Supply the `SHOPPER` credentials in the body.

**Test Data**
```json
{ "email": "demo@commerce.io", "password": "Password123!" }
```

**Expected Result**
- Status `200 OK`
- Body contains exactly the keys `token`, `tokenType`, `expiresAt`, `user`
- `tokenType` is `"Bearer"`
- `user.email` is `demo@commerce.io`, `user.role` is `USER`
- `token` is a non-empty string

---

#### TC-AUTH-LOGIN-002 — Login with valid ADMIN credentials
**Type:** Positive · **Priority:** High

**Steps:** As TC-001, using the `ADMIN` credentials.

**Test Data**
```json
{ "email": "admin@commerce.io", "password": "Admin123!" }
```

**Expected Result:** `200 OK`, and `user.role` is `ADMIN`.

> The role in the payload is informational. Authorisation is decided server-side from the token, so
> a client cannot escalate by editing this field.

---

#### TC-AUTH-LOGIN-003 — Issued token is usable on a protected endpoint
**Type:** Positive · **Priority:** Critical

**Steps**
1. Log in as `SHOPPER`; capture `token`.
2. Send `GET /api/cart` with header `Authorization: Bearer <token>`.

**Expected Result:** `200 OK`. A login that returns a token the API will not accept is worse than a
failed login, so this closes the loop.

---

#### TC-AUTH-LOGIN-004 — Response never exposes the password hash
**Type:** Security · **Priority:** Critical

**Steps:** Log in as `SHOPPER`. Serialise the entire response body to a string and lowercase it.

**Expected Result**
- The string contains no `password`, `passwordHash`, or `hash` key
- `user` contains exactly: `id`, `email`, `fullName`, `role`, `createdAt`

> Guards the `UserMapper` boundary. `UserResponse` has no password field, so there is no path by
> which a hash can reach a client — this test exists to keep it that way.

---

#### TC-AUTH-LOGIN-005 — Token is 64-char hex and unique per login
**Type:** Positive · **Priority:** High

**Steps:** Log in twice as `SHOPPER`, capturing both tokens.

**Expected Result**
- Each token is 64 characters (32 bytes of `SecureRandom`, hex-encoded)
- The two tokens are **not equal**

> A deterministic token would be guessable. This is a cheap, high-value assertion.

---

#### TC-AUTH-LOGIN-006 — `expiresAt` is two hours ahead
**Type:** Positive · **Priority:** Medium

**Steps:** Log in as `SHOPPER`; parse `expiresAt`.

**Expected Result:** `expiresAt − now ≈ 2 hours`, matching `commerce.auth.token-validity: PT2H`.

**Test note:** Allow a few seconds of tolerance for request latency — assert the difference lands
between 119 and 120 minutes rather than on an exact instant.

---

#### TC-AUTH-LOGIN-007 — Re-login does not invalidate the earlier token
**Type:** Positive · **Priority:** Medium

**Steps**
1. Log in as `SHOPPER`; capture `token_A`.
2. Log in again as `SHOPPER`; capture `token_B`.
3. Call `GET /api/cart` with `token_A`.

**Expected Result:** `200 OK`. Both tokens remain valid concurrently.

> This pins **current, intended** behaviour: tokens are additive, so a shopper on a phone is not
> logged out by signing in on a laptop. If a future story introduces single-session enforcement,
> this test should fail and be rewritten — that is the point of pinning it.

---

#### TC-AUTH-LOGIN-008 — Email is case-insensitive
**Type:** Edge · **Priority:** High

**Test Data**
```json
{ "email": "DEMO@COMMERCE.IO", "password": "Password123!" }
```

**Expected Result:** `200 OK`. `AuthService` lowercases the input and the repository lookup is
`findByEmailIgnoreCase`.

---

#### TC-AUTH-LOGIN-009 — Surrounding whitespace in the email is trimmed
**Type:** Edge · **Priority:** Medium

**Test Data**
```json
{ "email": "  demo@commerce.io  ", "password": "Password123!" }
```

**Expected Result:** `200 OK`. Mobile keyboards routinely append a trailing space.

---

#### TC-AUTH-LOGIN-010 — Unknown extra JSON fields are ignored
**Type:** Edge · **Priority:** Medium

**Test Data**
```json
{ "email": "demo@commerce.io", "password": "Password123!", "admin": true }
```

**Expected Result:** `200 OK`, and `user.role` is still `USER`.

> A mass-assignment probe. The unknown `admin` field must be discarded, never bound.

---

#### TC-AUTH-LOGIN-011 — Wrong password
**Type:** Negative · **Priority:** Critical

**Test Data**
```json
{ "email": "demo@commerce.io", "password": "WrongPass1!" }
```

**Expected Result:** `401` · `errorCode: INVALID_CREDENTIALS`. No `token` field present.

---

#### TC-AUTH-LOGIN-012 — Unknown email
**Type:** Negative · **Priority:** Critical

**Test Data**
```json
{ "email": "ghost@commerce.io", "password": "Password123!" }
```

**Expected Result:** `401` · `errorCode: INVALID_CREDENTIALS`.

---

#### TC-AUTH-LOGIN-013 — Wrong password and unknown email are indistinguishable
**Type:** Security · **Priority:** Critical

**Steps**
1. Execute TC-011; capture status, `errorCode`, and `message`.
2. Execute TC-012; capture the same.
3. Compare all three.

**Expected Result:** Status, `errorCode`, **and** `message` are byte-for-byte identical.

> Prevents account enumeration. If these ever diverge, an attacker can confirm which emails are
> registered by observing the response alone. This is the single most important negative test on
> this endpoint.
>
> **Known limitation:** only the *response body* is compared. Response *timing* still differs,
> because an unknown email skips the BCrypt comparison entirely. That is a real (if minor) side
> channel — see DEF-002 discussion.

---

#### TC-AUTH-LOGIN-014 — Password is case-sensitive
**Type:** Negative · **Priority:** High

**Test Data**
```json
{ "email": "demo@commerce.io", "password": "password123!" }
```

**Expected Result:** `401 INVALID_CREDENTIALS`. Contrast with TC-008: the *email* is
case-insensitive, the *password* is not.

---

#### TC-AUTH-LOGIN-015 — Password whitespace is not trimmed
**Type:** Edge · **Priority:** Medium

**Test Data**
```json
{ "email": "demo@commerce.io", "password": " Password123! " }
```

**Expected Result:** `401 INVALID_CREDENTIALS`.

> Deliberate and correct: a leading or trailing space is a legitimate password character. Trimming
> it would silently weaken every password that contains one.

---

#### TC-AUTH-LOGIN-016 — Blank email
**Type:** Negative · **Priority:** High

**Test Data**
```json
{ "email": "", "password": "Password123!" }
```

**Expected Result**
- `400` · `errorCode: VALIDATION_FAILED`
- `fieldErrors` contains exactly one entry, for field `email`

---

#### TC-AUTH-LOGIN-017 — Blank password
**Type:** Negative · **Priority:** High

**Test Data**
```json
{ "email": "demo@commerce.io", "password": "" }
```

**Expected Result:** `400 VALIDATION_FAILED`, one `fieldErrors` entry for `password`.

---

#### TC-AUTH-LOGIN-018 — Both fields absent
**Type:** Negative · **Priority:** Medium

**Test Data**
```json
{}
```

**Expected Result**
- `400 VALIDATION_FAILED`
- `fieldErrors` has **two** entries, for `email` and `password`
- Entries are sorted by field name — the payload is deterministic and safe to snapshot

---

#### TC-AUTH-LOGIN-019 — Explicit null values
**Type:** Negative · **Priority:** Medium

**Test Data**
```json
{ "email": null, "password": null }
```

**Expected Result:** Identical to TC-018. `@NotBlank` rejects `null` and `""` alike, so an absent
key and an explicit `null` must not diverge.

---

#### TC-AUTH-LOGIN-020 — Malformed or absent JSON body
**Type:** Negative · **Priority:** Medium

**Steps:** Send each of the following bodies:
1. `{"email":` — truncated JSON
2. *(no body at all)*

**Expected Result:** Both return `400` · `errorCode: MALFORMED_REQUEST_BODY`.

> Distinct from `VALIDATION_FAILED`: the request could not be *parsed*, so there are no fields to
> report errors against.

---

#### TC-AUTH-LOGIN-021 — Disabled account
**Type:** Negative · **Priority:** High · **Status:** ⚠️ Requires setup

**Pre-conditions:** No account is seeded inactive. Set one up first:

```sql
-- via H2 Console at http://localhost:8081/h2-console  (JDBC: jdbc:h2:mem:commercedb, user: sa)
UPDATE users SET active = FALSE WHERE email = 'demo@commerce.io';
```

**Test Data**
```json
{ "email": "demo@commerce.io", "password": "Password123!" }
```

**Expected Result:** `401` · `errorCode: ACCOUNT_DISABLED`.

> Deliberately **not** `INVALID_CREDENTIALS`. The credentials *were* correct, so telling the user
> to check their password would send them in circles. This leaks that the account exists — an
> accepted trade, since the caller already proved they hold the password.
>
> **Automation note:** the assertion depends on the check order in `AuthService.login` — password
> is verified *before* the active flag. A wrong password on a disabled account must still return
> `INVALID_CREDENTIALS`, not `ACCOUNT_DISABLED`. Cover both.

---

#### TC-AUTH-LOGIN-022 — Malformed email string
**Type:** Edge · **Priority:** Medium

**Test Data**
```json
{ "email": "notanemail", "password": "Password123!" }
```

**Expected Result:** `401 INVALID_CREDENTIALS` — **not** `400`.

> Intentional. `LoginRequest` carries no `@Email` constraint. Validating the format here would let
> an attacker distinguish "wrong shape" from "wrong password", and would lock out any account
> created before the format rule tightened. `RegisterRequest` *does* validate the format, which is
> the right place for it.

---

#### TC-AUTH-LOGIN-023 — SQL injection in the email field
**Type:** Security · **Priority:** High

**Test Data**
```json
{ "email": "demo@commerce.io' OR 1=1--", "password": "x" }
```

**Expected Result**
- `401 INVALID_CREDENTIALS`
- No `500`, no stack trace, no SQL fragment in the response body

> The lookup is a parameterised Spring Data query, so this is a regression guard rather than a
> live concern.

---

#### TC-AUTH-LOGIN-024 — Oversized password
**Type:** Boundary · **Priority:** Medium

**Test Data:** `email` = `demo@commerce.io`, `password` = 5,000 × `"a"`

**Expected Result:** `401 INVALID_CREDENTIALS`. No `500`, no timeout.

> Note the asymmetry: `RegisterRequest` caps the password at 72 characters (BCrypt's input limit),
> but `LoginRequest` deliberately does not — see §2. BCrypt silently truncates its input beyond 72
> bytes, which is why the cap belongs on registration.

---

#### TC-AUTH-LOGIN-025 — Wrong HTTP method
**Type:** Negative · **Priority:** Low

**Steps:** Send `GET /api/auth/login`.

**Expected Result:** `405` · `errorCode: METHOD_NOT_ALLOWED`.

---

#### TC-AUTH-LOGIN-026 — Missing `Content-Type` header ❌
**Type:** Negative · **Priority:** Medium · **Status:** **FAIL — DEF-001**

**Steps:** Send a valid JSON body with **no** `Content-Type` header.

**Expected Result:** `415 Unsupported Media Type`, with a stable `errorCode`.

**Actual Result:** `500` · `errorCode: INTERNAL_ERROR`.

---

#### TC-AUTH-LOGIN-027 — Unsupported `Content-Type` ❌
**Type:** Negative · **Priority:** Medium · **Status:** **FAIL — DEF-001**

**Steps:** Send a valid JSON body with `Content-Type: text/plain`.

**Expected Result:** `415 Unsupported Media Type`.

**Actual Result:** `500` · `errorCode: INTERNAL_ERROR`.

---

#### TC-AUTH-LOGIN-028 — Repeated failed logins are not throttled ⚠️
**Type:** Security · **Priority:** High · **Status:** **Documents a gap — DEF-002**

**Steps:** Send 20 consecutive requests with `SHOPPER`'s email and a wrong password.

**Expected Result (current):** All 20 return `401 INVALID_CREDENTIALS`. No lockout, no delay, no
`429`.

**Expected Result (desired):** After N failures the account or IP is throttled — `429 Too Many
Requests` or a temporary lockout.

> This test currently **passes** against the implementation while documenting behaviour that is
> wrong for production. Keep it, and invert it when rate limiting lands.

---

## 6. BDD Scenarios

For a Cucumber / Rest Assured suite. These mirror §5 and are not additional coverage.

```gherkin
Feature: User Login
  As a registered shopper
  I want to exchange my credentials for a bearer token
  So that I can access my cart, orders, and checkout

  Background:
    Given the Commerce API is running
    And the demo accounts have been seeded

  @smoke @positive
  Scenario: Successful login with valid credentials
    When I log in with email "demo@commerce.io" and password "Password123!"
    Then the response status should be 200
    And the response should contain a bearer token
    And the token type should be "Bearer"
    And the user role should be "USER"
    And the response should not contain any password field

  @positive
  Scenario: The issued token grants access to a protected endpoint
    Given I have logged in as "demo@commerce.io"
    When I request my cart with the issued token
    Then the response status should be 200

  @positive
  Scenario Outline: Email is normalised before lookup
    When I log in with email "<email>" and password "Password123!"
    Then the response status should be 200

    Examples:
      | email               |
      | demo@commerce.io    |
      | DEMO@COMMERCE.IO    |
      | Demo@Commerce.Io    |
      |   demo@commerce.io  |

  @negative @security
  Scenario Outline: Bad credentials never reveal whether the account exists
    When I log in with email "<email>" and password "<password>"
    Then the response status should be 401
    And the error code should be "INVALID_CREDENTIALS"

    Examples:
      | email              | password       | note                |
      | demo@commerce.io   | WrongPass1!    | wrong password      |
      | ghost@commerce.io  | Password123!   | unknown account     |
      | demo@commerce.io   | password123!   | wrong case          |
      | demo@commerce.io   |  Password123!  | untrimmed password  |
      | notanemail         | Password123!   | malformed email     |

  @negative @security
  Scenario: A wrong password and an unknown email are indistinguishable
    When I log in with email "demo@commerce.io" and password "WrongPass1!"
    And I record the response
    And I log in with email "ghost@commerce.io" and password "Password123!"
    Then both responses should have an identical status, error code, and message

  @negative @validation
  Scenario Outline: Blank fields are rejected before authentication is attempted
    When I log in with email "<email>" and password "<password>"
    Then the response status should be 400
    And the error code should be "VALIDATION_FAILED"
    And the field errors should mention "<field>"

    Examples:
      | email            | password     | field    |
      |                  | Password123! | email    |
      | demo@commerce.io |              | password |

  @negative
  Scenario: A malformed body is rejected as unparseable, not as invalid
    When I log in with the raw body "{\"email\":"
    Then the response status should be 400
    And the error code should be "MALFORMED_REQUEST_BODY"

  @negative
  Scenario: A disabled account is told its account is disabled
    Given the account "demo@commerce.io" has been deactivated
    When I log in with email "demo@commerce.io" and password "Password123!"
    Then the response status should be 401
    And the error code should be "ACCOUNT_DISABLED"

  @negative @defect
  Scenario: An unsupported content type should be rejected as 415
    When I log in with a valid body and content type "text/plain"
    Then the response status should be 415
    # CURRENTLY FAILS: returns 500 INTERNAL_ERROR. See DEF-001.
```

---

## 7. Defects Found

### DEF-001 — Unsupported or missing `Content-Type` returns `500` instead of `415`

**Severity:** Medium · **Found by:** TC-AUTH-LOGIN-026, TC-AUTH-LOGIN-027

**Reproduce**
```bash
curl -i -X POST http://localhost:8081/api/auth/login \
  -d '{"email":"demo@commerce.io","password":"Password123!"}'   # no Content-Type
```

**Actual**
```json
{ "status": 500, "errorCode": "INTERNAL_ERROR", "message": "An unexpected error occurred" }
```

**Expected:** `415 Unsupported Media Type` with a stable `errorCode`.

**Root cause:** `GlobalExceptionHandler` has no handler for
`HttpMediaTypeNotSupportedException`, so Spring's exception falls through to the catch-all
`@ExceptionHandler(Exception.class)`, which maps everything to `500`.

**Impact:** A client error is reported as a server error. It is logged at `ERROR` with a full stack
trace, so a misconfigured client will pollute production logs and alerting. It also affects *every*
endpoint, not just login.

**Suggested fix** — add to `GlobalExceptionHandler`:
```java
@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(
        HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
            .body(ErrorResponse.of(415, "UNSUPPORTED_MEDIA_TYPE",
                    "Content-Type must be application/json", request.getRequestURI()));
}
```

---

### DEF-002 — No rate limiting on failed login attempts

**Severity:** High (production) / Accepted (playground) · **Found by:** TC-AUTH-LOGIN-028

Unlimited wrong-password attempts are permitted: no lockout, no backoff, no `429`. The endpoint is
open to credential stuffing and brute force.

A secondary, lower-severity issue rides along: an **unknown email skips the BCrypt comparison**, so
it returns measurably faster than a known email with a wrong password. TC-013 proves the *bodies*
are identical, but response timing still distinguishes the two. The usual mitigation is to compare
against a dummy hash when no user is found, so both paths pay the same cost.

Reasonable to defer in a playground; must be recorded before this pattern is copied anywhere real.

---

## 8. Coverage

| Dimension | Covered |
|---|---|
| Happy path | TC-001, 002, 003 |
| Authentication failure | TC-011, 012, 014, 015, 021, 022 |
| Input validation | TC-016, 017, 018, 019, 020 |
| Normalisation / equivalence classes | TC-008, 009, 010 |
| Boundary values | TC-024 |
| Security | TC-004, 013, 023, 028 |
| Token semantics | TC-005, 006, 007 |
| Protocol / HTTP correctness | TC-025, 026, 027 |

**Not covered here** (separate suites): token expiry after 2 h, token revocation, registration,
concurrent logins for one account, and the behaviour of protected endpoints with an expired token.

---

## 9. Automation Notes

- **Assert on `errorCode`, never `message`.** Messages are free to change; codes are the contract.
- **Do not hard-code an `expiresAt` instant.** Assert the *interval* (TC-006) with tolerance.
- **These cases are order-independent.** None mutates login state, except TC-021, which must
  restore `active = TRUE` in teardown or run against a fresh context.
- **Prefer `@ParameterizedTest`** for TC-008/009 (normalisation) and TC-011/012/014/015 (the
  `INVALID_CREDENTIALS` family) — they differ only in data.
- **TC-013 must compare two live responses**, not two hard-coded strings. The whole point is that
  the two code paths agree with each other, whatever they happen to say.
- **BCrypt runs at strength 4** in this project (`PasswordConfig`) to keep suites fast. A login
  costs ~1 ms rather than ~100 ms, so TC-028's 20 attempts are cheap.
