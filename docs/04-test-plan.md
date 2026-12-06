# 04 — Test Plan

## 1. Strategy

| Level | Tooling | Scope | Owner |
|---|---|---|---|
| Unit | JUnit 5, Mockito, AssertJ (all via `spring-boot-starter-*-test`) | Pure business rules: pricing, coupons, delivery, masking/Luhn, rating maths, status transitions, gateway simulation | WP that owns the class (WP0 for `common`) |
| Web / integration (per module) | `@IntegrationTest` = `@SpringBootTest` + `@AutoConfigureMockMvc` + `@ActiveProfiles("test")` + `MutableClock`; H2 in-memory `MODE=PostgreSQL` loaded from the real `schema.sql` + `data.sql` | Every endpoint: happy path, validation (400), auth (401/403), ownership (404), main business errors (409/422), JSON shape vs `openapi.yaml` | Each feature WP for its endpoints |
| Cross-module journeys | `@JourneyTest` = `@IntegrationTest` on a **separate** H2 database (`bookworm_journeys`), real JWTs (register/login through the API), JDBC for side-effect checks | End-to-end purchase, cancel/refund, return, failed payment, entitlement | WP-Test |
| Smoke (system) | `scripts/smoke-test.sh` (bash + curl + jq) against `./mvnw spring-boot:run` on PostgreSQL 16 :5434, followed by `psql` checks | Full happy path + key negative checks on real DB | WP-Test (script), WP-QA (execution evidence) |
| Contract | `bookstore-api/scripts/check-spec-conformance.py` (python3 + PyYAML): diffs the running app's `/v3/api-docs` against `docs/openapi.yaml` (operations, success codes; parameter names as warnings) | Implementation parity with the spec | WP-Test |

Spring Boot 4 notes for test authors: MockMvc auto-config lives in `spring-boot-starter-webmvc-test` (`org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`); use `@MockitoBean` (`org.springframework.test.context.bean.override.mockito`) instead of the removed `@MockBean`; `SecurityMockMvcRequestPostProcessors.jwt()` from `spring-security-test`. Verify package names against the jars if the IDE disagrees — do not add dependencies.

### 1.1 Test-data and isolation rules

1. The H2 database is shared by all tests in one cached Spring context. Seed data is **read-only** for tests: never change seed prices, policies, coupons' limits, or seed users' wallets.
2. Module integration tests are annotated `@Transactional` (rollback per test) **unless** they need committed data across requests; those tests register a fresh user (`TestUsers.register(mockMvc, "it-" + UUID + "@example.com")`) and only touch that user's data.
3. Assertions on shared counters (stock, copiesSold, coupon usedCount, rating) use **deltas** (read before, act, read after), never absolute values — except in `@Transactional` tests.
4. Tests that move time call `mutableClock.advance(...)` and `mutableClock.reset()` in `@AfterEach`. Base instant: **2026-12-07T04:30:00Z (Mon 10:00 IST)**.
5. Look up seed ids by natural keys (`BookRepository`/API by slug, `UserRepository.findByEmailIgnoreCase`) — never hard-code numeric ids.
6. Naming: `<ClassUnderTest>Test` (unit), `<Feature>ControllerTest` (module integration), `*JourneyTest` in package `it` (journeys). All names end in `Test` so the default Surefire configuration runs them — do not add Failsafe.

### 1.2 Entry / exit criteria

* Entry: WP0 merged; `docs/openapi.yaml` validated.
* Exit: `./mvnw clean verify` green on JDK 17 without Docker; smoke script exit 0 on PostgreSQL; every FR in §6 has ≥1 passing test; no open defect of severity High.

---

## 2. Unit tests (business rules)

| ID | Class under test (WP) | Cases | Rule |
|---|---|---|---|
| UT-PRC-01 | `PricingCalculator` (WP0) | 01 §5 worked example: lines 149+399, coupon 100, 50 points → subtotal 548.00, taxable 398.00, tax 19.90, delivery 0.00, total 417.90, pointsToEarn 4, maxRedeemable 89 | BR-PRC-1..8 |
| UT-PRC-02 | `PricingCalculator` | subtotal 149, REGIONAL → delivery 50.00; LOCAL 30.00; NATIONAL 80.00; subtotal exactly 499.00 → free; all-EBOOK → 0 even below threshold; `amountToFreeDelivery` = 350.00 for 149 | BR-PRC-6 |
| UT-PRC-03 | `PricingCalculator` | redeem 90 when max 89 → `POINTS_REDEEM_LIMIT_EXCEEDED`; redeem 60 with 50 available → `POINTS_INSUFFICIENT`; redeem 0 ok; tax rounding HALF_UP (taxable 0.10 → tax 0.01) | BR-PRC-3, 5 |
| UT-CPN-01 | `CouponEvaluator` (WP0) | FLAT 100 min 499 at 548 → 100; at 498.99 → `COUPON_MIN_ORDER_NOT_MET`; PERCENT 10 cap 150 at 2000 → 150; PERCENT never > subtotal; inactive/null → `COUPON_INVALID`; before validFrom / after validTo → `COUPON_EXPIRED`; usedCount = usageLimit → `COUPON_USAGE_EXCEEDED`; per-user limit reached → `COUPON_USAGE_EXCEEDED` | BR-PRC-2 |
| UT-DLV-01 | `DeliveryEstimator` (WP0) | zone: 560034→LOCAL, 562101→REGIONAL, 400001→NATIONAL, null→REGIONAL, allDigital→DIGITAL; ETA from Mon 2026-12-07: 2 days LOCAL → 12-09; 3 days NATIONAL → 12-12; result Sunday 12-13 → 12-14; DIGITAL → 12-07 | BR-SHP-1, 2 |
| UT-UTL-01 | `MaskingUtil`, `ReferenceGenerator`, `SlugUtil` (WP0) | Luhn true for 4111111111111111/4000000000000002/5555555555554444, false for 4111111111111112; mask; network VISA/MASTERCARD/RUPAY; UPI mask `ri****@okaxis`; formats `BW-\d{8}-[A-Z0-9]{6}`, `TXN[A-Z0-9]{12}`, `BWTRK\d{10}`; slugify punctuation/apostrophes | BR-PAY-3, BR-SHP-3 |
| UT-JWT-01 | `JwtService` + decoder (WP0) | issued token decodes; claims sub/email/roles/jti/iss; expiry = 60 min (clock); token with revoked jti fails validation; tampered signature fails | NFR-01, FR-03 |
| UT-ORD-01 | `OrderStatus.canTransitionTo` (WP0) | full 7×7 matrix matches 02 §3.1 | BR-ORD-1 |
| UT-ORD-02 | `OrderStatusService` (WP6, mocks) | CONFIRMED sets confirmedAt, pointsEarned, increments copiesSold, publishes event; CANCELLED from CONFIRMED restores stock and decrements copiesSold; illegal transition → `INVALID_STATUS_TRANSITION` | BR-ORD-1, 4 |
| UT-ORD-03 | `OrderCommandService` (WP6) | cancel at placedAt+48h exactly → allowed; +48h+1s → `CANCELLATION_WINDOW_EXPIRED`; SHIPPED → `INVALID_ORDER_STATE`; return at deliveredAt+7d ok, +7d+1s → `RETURN_WINDOW_EXPIRED` | BR-ORD-2, 3 |
| UT-PAY-01 | `SimulatedPaymentGateway` (WP7) | 4111…1111 success; …0002 declined "Card declined by issuer"; UPI `fail…` declined; others success | BR-PAY-1 |
| UT-PAY-02 | `PaymentService` (WP7, mocks) | expiry 11/2026 with clock Dec 2026 → 400 field `card.expiry`; missing card for CREDIT_CARD → `PAYMENT_METHOD_DETAILS_REQUIRED`; completing twice → `PAYMENT_ALREADY_COMPLETED`; WALLET insufficient → FAILED without debit | FR-61, BR-PAY-2 |
| UT-WAL-01 | `GiftPointService` (WP7) | REDEEM debits & ledger balanceAfter; REVERSAL clamps at balance; RESTORE credits; welcome bonus row | BR-PRC-8, 9, BR-ORD-6 |
| UT-REV-01 | `RatingCalculator` (WP4) | create/update/delete formulas of BR-REV-2 incl. 4.80×96 + 1★ → 4.76, delete back → 4.80, last review deleted → 0.00 | BR-REV-2 |
| UT-CRT-01 | `CartService` (WP5, mocks) | add increments quantity; 11 → `QUANTITY_LIMIT_EXCEEDED`; EBOOK 2 → `QUANTITY_LIMIT_EXCEEDED`; > stock → `OUT_OF_STOCK` | BR-CRT-1 |
| UT-CAT-01 | `SectionService` / `RelatedBooksService` (WP2, H2 slice or mocks) | recommendation scoring order; bestseller month boundary (order confirmed 2026-11-30T18:29Z = Nov 30 23:59 IST excluded, 18:31Z included); related lists disjoint and exclude self | FR-14..17 |

---

## 3. Module integration tests (MockMvc + H2), one class per controller

Each row lists the minimum cases; every class also asserts `Content-Type: application/problem+json` and `code` on error responses.

| ID | Endpoint group (WP) | Cases |
|---|---|---|
| IT-AUTH-01 | `/auth/*` (WP1) | register 201 + token + role CUSTOMER; duplicate email (case-insensitive) 409 `EMAIL_ALREADY_REGISTERED`; weak password 400 with `errors[].field=password`; login seed reader 200; wrong password 401 `INVALID_CREDENTIALS`; `/auth/me` with real token 200; logout 204 then `/auth/me` 401 `TOKEN_REVOKED`; `PUT /auth/me` updates phone, returns `+91…` |
| IT-ADDR-01 | `/addresses` (WP1) | create first → isDefault true; second with makeDefault → first loses default; invalid pincode `012345` 400; other user's address 404; delete default promotes remaining; `PUT …/default` |
| IT-CAT-01 | `/categories` (WP2) | 23 items, sorted by sortOrder; `self-help` bookCount 5 for guest; `/categories/unknown` 404 |
| IT-CAT-02 | `GET /books` (WP2) | default page size 20, totalElements 24 for guest / 26 for customer; `q=focus` first result "The Art of Focus"; `category=fiction` includes children; `format=EBOOK&format=HARDCOVER`; `minPrice=100&maxPrice=300`; `language=Hindi` → 1; sort price_asc first = The Vanishing House (99.00); `minPrice=500&maxPrice=100` 400; `size=500` clamped to 100 |
| IT-CAT-03 | `GET /books/{id}` (WP2) | Joy detail fields (breadcrumb, publisher, copiesSold 145, coverBackUrl, estimatedDeliveryDate 2026-12-10); members-only book: guest 404, customer 200; unknown 404 |
| IT-CAT-04 | `/books/{id}/related`, `/sections/*` (WP2) | acceptance values of WP2 in 03 §7; `limit` honoured |
| IT-CAT-05 | `/authors`, `/publishers` (WP2) | list/search `q=reed`; detail Daniel Reed followerCount ≥1, followedByMe true for reader; `/authors/{id}/books` 2 books; publisher ABC books |
| IT-STO-01 | `/store/policy`, `/admin/stores*`, `/admin/catalogs/*` (WP3) | public policy values (48, 7, 499.00, 5.00…); customer → 403; create store 201 + policy exists; duplicate code 409; makeDefault switches default; catalog create/update; delete non-empty catalog 409 `CATALOG_NOT_EMPTY` |
| IT-ADM-01 | `/admin/books*` (WP3) | create 201 + Location; duplicate ISBN 409; unknown authorId 404; update; stock PATCH; delete → public detail 404, admin GET still 200 with active=false; list `active=false` filter |
| IT-ADM-02 | `/admin/categories|authors|publishers` (WP3) | create with auto slug; duplicate slug 409; delete used category/author/publisher 409 `RESOURCE_IN_USE`; delete unused 204 |
| IT-REV-01 | reviews (WP4) | list Joy reviews (seed review present, reviewerName "Riya S.", verifiedPurchase true); create 201 updates book rating (delta); duplicate 409; comment 101 chars 400; rating 6 400; edit own 200; edit other's 404; admin delete any 204; guest POST 401 |
| IT-WSH-01 | wishlist & writers (WP4) | add 201 then 200 (idempotent); list contains BookSummary; remove 204 twice; members-only book add as customer OK; follow/unfollow 204 idempotent; `/me/writers/books` |
| IT-CRT-01 | cart (WP5) | empty cart for new user; add Joy+Focus → summary values of WP5 acceptance; update qty 3; remove line; clear 204; `/cart/count`; quantity 11 → 422; unknown book 404; guest 401 |
| IT-CPN-01 | coupons (WP5) | public list excludes `EXPIRED50`; validate WELCOME100 valid/min-order/expired/unknown (`COUPON_INVALID`)/empty cart (`CART_EMPTY`); admin CRUD, duplicate code 409, PERCENT 150 → 400, delete deactivates |
| IT-CRT-02 | buy-again (WP5) | on seed reader order: Joy added; on other user's order 404; inactive book skipped `UNAVAILABLE` |
| IT-ORD-01 | checkout & orders (WP6) | preview matches worked example; place order 201 with Location, status PENDING_PAYMENT, items snapshot, stock delta −1, `OrderPlacedEvent` recorded; empty cart 422 `CART_EMPTY`; foreign address 404; coupon below min 422 `COUPON_MIN_ORDER_NOT_MET`; redeem over limit 422; list/history newest first + status filter; detail of other user's order 404 |
| IT-ORD-02 | cancel / return / address / confirmation (WP6) | cancel PENDING_PAYMENT 200 → stock restored; cancel after 49 h 422; confirmation of unpaid order 422 `INVALID_ORDER_STATE`; change address PENDING_PAYMENT re-prices delivery; return on non-delivered 422 |
| IT-ORD-03 | admin orders (WP6) | list filter by status; PATCH SHIPPED from PENDING_PAYMENT 422 `INVALID_STATUS_TRANSITION`; status `CONFIRMED` in body 400; customer token 403 |
| IT-PAY-01 | payments (WP7) | initiate 201 amount = order total; initiate for confirmed order 422; complete card success → order CONFIRMED (event chain inside module: assert via `OrderRepository`) — *in WP7 isolated build the WP6 listener is absent; assert `PaymentSucceededEvent` with `@RecordApplicationEvents` instead*; decline card FAILED; bad Luhn 400; UPI success masks id; complete twice 409; other user's payment 404; `/orders/{id}/payments` |
| IT-WAL-01 | wallet (WP7) | new user wallet: balance 0.00, 50 points (requires WP1 register → only in full build; in WP7 isolated tests publish `UserRegisteredEvent` directly); top-up 500 → balance + ledger row; top-up 0 → 400; ledger pagination |
| IT-SHP-01 | shipping (WP8) | quote acceptance values of WP8; estimate endpoint; guest quote without items 400; quote for authenticated cart; listener: publish `OrderStatusChangedEvent(CONFIRMED)` for a seeded/test order → FORWARD shipment; SHIPPED → IN_TRANSIT; `/orders/{id}/shipments` owner 200, other 404; track by number |
| IT-SEC-01 | security (WP0) | public GET endpoints reachable without token; `/admin/**` 403 for customer; expired token (clock +61 min) 401; malformed `Authorization` 401 ProblemDetail |

---

## 4. Cross-module journey tests (WP-Test, package `it`, full build)

All use real tokens obtained through `/auth/register` / `/auth/login`, fresh users, and assert DB state with JDBC where noted.
Journeys commit paid orders dated in the test clock's month; they therefore run on their own in-memory database
(`@JourneyTest`, package `com.bookworm.bookstore.it`) so that month-based expectations of the module tests
(e.g. "Bestsellers this Month") are not disturbed. Tokens expire after 60 minutes of clock time, so journeys that
move the `MutableClock` log in again (`relogin`).

| ID | Journey | Steps & assertions |
|---|---|---|
| JT-01 | **Happy purchase (journey steps 1–12)** | register (wallet 50 pts) → browse `/categories`, `/books?category=self-help` → `/books/{joy}` + `/related` → add Joy + Focus → add address 560034 → `/coupons/validate WELCOME100` → `/checkout/preview` (redeem 50) total 417.90 → `POST /orders` 201 PENDING_PAYMENT; cart count 0; points 0 → `POST /payments` CREDIT_CARD (payable 417.90) → complete 4111… SUCCESS → order CONFIRMED, `pointsEarned` 4, wallet points 4, FORWARD shipment CREATED (LOCAL, ETA 2026-12-10 = Mon + 3 days, max(2,3)), copiesSold delta +1 each, coupon usedCount delta +1 → `/orders/{id}/confirmation` message "Your purchase of the following reads is successful" with 2 items |
| JT-02 | **Cancel within 48 h with refund** | JT-01 up to CONFIRMED → clock +47 h → cancel 200 → status CANCELLED; payment REFUNDED with refund ORIGINAL_METHOD 417.90; points: +50 RESTORE, −4 REVERSAL → balance 50; stock and copiesSold deltas back to 0; coupon redemption removed (WELCOME100 usable again by validate); shipment CANCELLED; `canCancel` false |
| JT-03 | **Cancel after window rejected** | place + pay → clock +49 h → cancel 422 `CANCELLATION_WINDOW_EXPIRED`; nothing changed |
| JT-04 | **Failed payment then retry** | place order → complete with 4000000000000002 → FAILED, order PENDING_PAYMENT, no points earned → initiate again UPI → `fail@upi` FAILED → initiate WALLET with 0 balance → FAILED "Insufficient wallet balance" → top-up 1000 → WALLET SUCCESS → wallet balance 1000 − total; `/orders/{id}/payments` lists 4 attempts newest first |
| JT-05 | **Fulfilment and return** | paid order → admin SHIPPED (shipment IN_TRANSIT) → DELIVERED → customer return (reason) → RETURN_REQUESTED + RETURN shipment → admin RETURNED → refund, stock restored, points reversed/restored, coupon stays consumed → return again 422 |
| JT-06 | **Wallet payment cancelled → refund to wallet** | top-up 500 → eBook The Vanishing House (99.00 + 4.95 tax, DIGITAL, delivery 0 → 103.95) → WALLET pay → balance 396.05 → cancel → refund WALLET → balance 500.00; DIGITAL shipment CANCELLED |
| JT-07 | **Entitlement** | guest cannot see/add members-only book (404 on detail; not in lists); customer can view, add to cart and buy it |
| JT-08 | **Buy it again & recommendations** | after JT-01 delivered: `/orders/{id}/buy-again` → cart has both books; `/sections/recommended` for this user excludes purchased books |
| JT-09 | **Reviews verified purchase** | before purchase review → verifiedPurchase false (then delete); after CONFIRMED → true; rating delta applied |
| JT-10 | **Modify order address** | place order to 560034 (LOCAL, small order 149 → charge 30) → change to 400001 while PENDING_PAYMENT → delivery 80, total recomputed; after payment change to another NATIONAL address OK, to LOCAL 422 `ADDRESS_CHANGE_REPRICES_ORDER` |
| JT-11 | **Logout** | logout → same token on `/cart` 401 `TOKEN_REVOKED`; new login works |

Implementation (all in `src/test/java/com/bookworm/bookstore/it/`, base class `JourneySupport`):

| ID | Test class · method |
|---|---|
| JT-01 | `PurchaseJourneyTest.happyPurchase` |
| JT-02 | `PurchaseJourneyTest.cancelWithinWindowRefundsEverything` |
| JT-03 | `PurchaseJourneyTest.cancelAfterWindowRejected` |
| JT-04 | `PaymentJourneyTest.failedPaymentsThenRetry` |
| JT-05 | `FulfilmentJourneyTest.fulfilmentAndReturn`, `FulfilmentJourneyTest.returnAfterWindowRejected` (7-day window) |
| JT-06 | `PaymentJourneyTest.walletPaymentCancelledRefundsToWallet` |
| JT-07 | `EntitlementJourneyTest.membersOnlyBooks` |
| JT-08 | `FulfilmentJourneyTest.buyAgainAndRecommendations` |
| JT-09 | `ReviewJourneyTest.verifiedPurchaseReviews` |
| JT-10 | `OrderAddressJourneyTest.modifyOrderAddress`, `.addressChangeAfterConfirmationReroutesShipment` (shipment follows the address — `OrderAddressChangedEvent`), `.addressChangeBetweenInitiateAndComplete` (no under-payment after re-pricing) |
| JT-11 | `LogoutJourneyTest.logoutRevokesToken`, `LogoutJourneyTest.tokenExpires` |

---

## 5. End-to-end smoke test against real PostgreSQL (`bookstore-api/scripts/smoke-test.sh`)

Preconditions: PostgreSQL 16 container on `localhost:5434` (db/user/password `bookworm`); app started with `./mvnw spring-boot:run` (default profile); `curl`, `jq` installed; `psql` on PATH, or else the script runs `docker exec bookworm-postgres psql` (`PG_CONTAINER` overrides the name). Script: `set -euo pipefail`, `BASE=${BASE:-http://localhost:8080/api/v1}`, helper `req METHOD PATH [BODY] [TOKEN]` that prints status + body and an `expect_status` assertion; unique email `smoke+$(date +%s)@example.com`; prints `PASS <step>` per step, exits non-zero on the first failure.

| # | Request | Expect |
|---|---|---|
| S01 | `GET /actuator/health` (server root) | 200, `status=UP` |
| S02 | `GET /categories` | 200, ≥23 items, includes slug `romance` |
| S03 | `GET /books?category=self-help&sort=price_asc` | 200, `totalElements=5`; first "Meditations for the Modern Mind" (129, also linked to self-help in the seed), second "Joy of Minimalism" (149) |
| S04 | `GET /books/{joyId}`, `GET /books/{joyId}/related`, `GET /sections/bestsellers`, `GET /sections/new-launches` | 200; detail `publisher.name="ABC Publishers"` |
| S05 | `POST /auth/register` new user | 201, token saved as `$TOKEN` |
| S06 | `GET /wallet` | 200, `giftPoints=50`, `balance=0` |
| S07 | `POST /addresses` (Bengaluru 560034) | 201, `isDefault=true`, id saved |
| S08 | `POST /cart/items` Joy ×1, Art of Focus ×1; `GET /cart` | 200, `summary.subtotal=548`, `totalQuantity=2` |
| S09 | `POST /coupons/validate {"code":"WELCOME100"}` | 200, `valid=true`, `discountAmount=100` |
| S10 | `POST /checkout/preview {addressId, WELCOME100, redeemPoints:50}` | 200, `priceSummary.totalAmount=417.9` |
| S11 | `POST /orders` same body | 201, `status=PENDING_PAYMENT`, order id + number saved |
| S12 | `GET /cart/count` | `totalQuantity=0` |
| S13 | `POST /payments {orderId, CREDIT_CARD}` → `POST /payments/{id}/complete` card 4000000000000002 | 201 then 200 `status=FAILED` |
| S14 | `POST /payments` again → complete card 4111111111111111 / 08/2029 / 123 | 200 `status=SUCCESS`, `maskedCard=XXXX-XXXX-XXXX-1111` |
| S15 | `GET /orders/{id}`, `GET /orders/{id}/confirmation`, `GET /orders/{id}/shipments` | `CONFIRMED`; message "Your purchase of the following reads is successful"; one FORWARD shipment `CREATED` |
| S16 | `GET /wallet` | `giftPoints=4` |
| S17 | `POST /books/{joyId}/reviews {rating:5, comment:"Great smoke test read"}` | 201, `verifiedPurchase=true` |
| S18 | admin `POST /auth/login` (admin@bookworm.in / Admin@123) → `PATCH /admin/orders/{id}/status SHIPPED` then `DELIVERED` | 200 each; shipment `DELIVERED` |
| S19 | customer `POST /orders/{id}/return {reason}` → admin `PATCH … RETURNED` | `RETURN_REQUESTED` then `RETURNED`; `GET /orders/{id}/payments` first item `status=REFUNDED` |
| S20 | `GET /wallet` | `giftPoints=50` (4 reversed, 50 restored) |
| S21 | `POST /orders/{id}/buy-again` | 200, `addedBookIds` length 2 |
| S22 | `GET /admin/stores` with customer token | 403, `code=FORBIDDEN` |
| S23 | `GET /books/999999` | 404, `code=NOT_FOUND`, content-type `application/problem+json` |
| S24 | `POST /auth/logout` → `GET /auth/me` | 204 then 401 |

Additional steps in the script so that every HTTP verb is exercised and persisted:

| # | Request | Expect |
|---|---|---|
| S05b | `PUT /auth/me` (phone) | 200, `phone=+919123456780` |
| S07 | + `POST` 560001 / 400001 / 110001 addresses, `PUT /addresses/{id}`, `DELETE /addresses/{id}` | 201/200/204, 3 addresses left |
| S08a | `POST /wishlist`, `GET /wishlist`, `DELETE /wishlist/{bookId}` | 201, 1 item, 204 |
| S08 | + `PUT /cart/items/{joy}` qty 3 → 1, `DELETE /cart/items/{ebook}` | 200 |
| S12b | `PATCH /orders/{id}/address` (560001, PENDING_PAYMENT) | 200, same total (LOCAL, free delivery) |
| S15b | `PATCH /orders/{id}/address` (400001, CONFIRMED, free delivery) → `GET /orders/{id}/shipments`, `GET /shipments/track/{no}` | order NATIONAL; shipment pincode 400001, zone NATIONAL, ETA = order ETA |
| S17 | + `PUT /reviews/{id}` rating 4 | 200 |
| S21b | `DELETE /cart` | 204, count 0 |

**DB verification** — asserted by the script (steps D01–D15: the queries below plus profile phone, addresses, review, wishlist, cart, revoked token and seed-book count; D06 also checks both shipments went to 400001/NATIONAL after S15b):

```sql
-- order persisted with snapshot amounts and final status
SELECT order_number, status, subtotal, coupon_discount, points_redeemed, tax_amount, delivery_charge, total_amount, points_earned
FROM orders WHERE order_number = :'order_number';                          -- RETURNED, 548.00, 100.00, 50, 19.90, 0.00, 417.90, 4 (ship_pincode 400001, NATIONAL)
SELECT status, history_count FROM (SELECT o.status, (SELECT count(*) FROM order_status_history h WHERE h.order_id = o.id) history_count FROM orders o WHERE o.order_number = :'order_number') x;  -- 6 rows of history
SELECT payment_method, status, masked_card, card_last4 FROM payments WHERE order_id = :order_id ORDER BY id;  -- FAILED + REFUNDED, no full PAN anywhere (p::text NOT LIKE '%4111111111111111%')
SELECT destination, amount FROM refunds WHERE order_id = :order_id;          -- ORIGINAL_METHOD 417.90
SELECT shipment_type, status, destination_pincode, zone FROM shipments WHERE order_id = :order_id ORDER BY id;  -- FORWARD/RETURN DELIVERED, 400001, NATIONAL
SELECT txn_type, points, balance_after FROM gift_point_transactions g JOIN wallets w ON w.id = g.wallet_id
  JOIN users u ON u.id = w.user_id WHERE u.email = :'email' ORDER BY g.id;  -- WELCOME_BONUS 50, REDEEM -50, EARN 4, RESTORE 50, REVERSAL -4
SELECT count(*) FROM coupon_redemptions r JOIN orders o ON o.id = r.order_id WHERE o.order_number = :'order_number';  -- 1 (not released on return)
```

The script re-run must also succeed (new user each run); restarting the app must not duplicate seed rows (`SELECT count(*) FROM books` stays at 26 + admin-created books).

---

## 6. Traceability (FR → tests)

Test classes live under `bookstore-api/src/test/java/com/bookworm/bookstore/` (package shown); journeys are in `it/`.
`S..`/`D..` are steps of `bookstore-api/scripts/smoke-test.sh`. Every class listed runs in `./mvnw clean install`.

### 6.1 Test ID → class

| ID | Class |
|---|---|
| UT-PRC-01..03 | `common.pricing.PricingCalculatorTest` |
| UT-CPN-01 | `common.pricing.CouponEvaluatorTest` |
| UT-DLV-01 | `common.pricing.DeliveryEstimatorTest` |
| UT-UTL-01 | `common.util.UtilitiesTest` |
| UT-JWT-01 | `security.JwtServiceTest` |
| UT-ORD-01 / 02 / 03 | `order.domain.OrderStatusTest` / `order.service.OrderStatusServiceTest` / `order.service.OrderCommandServiceTest` |
| UT-PAY-01 / 02 | `payment.service.SimulatedPaymentGatewayTest` / `payment.service.PaymentServiceTest` |
| UT-WAL-01 | `wallet.service.GiftPointServiceTest` |
| UT-REV-01 | `review.service.RatingCalculatorTest` |
| UT-CRT-01 | `cart.service.CartServiceTest` |
| UT-CAT-01 | `catalog.SectionServiceTest` |
| UT-SHP-01 (new) | `shipping.ShipmentServiceAddressChangeTest` (forward shipment follows an address change) |
| IT-AUTH-01 | `user.web.AuthControllerTest` |
| IT-ADDR-01 | `user.web.AddressControllerTest` |
| IT-CAT-01..05 | `catalog.CategoryControllerTest`, `catalog.BookSearchControllerTest`, `catalog.BookDetailControllerTest`, `catalog.RelatedAndSectionsControllerTest`, `catalog.AuthorAndPublisherControllerTest` |
| IT-STO-01 | `store.StorePolicyControllerTest`, `admin.store.AdminStoreControllerTest` |
| IT-ADM-01 / 02 | `admin.catalog.AdminBookControllerTest` / `admin.catalog.AdminMasterDataControllerTest` |
| IT-REV-01 | `review.web.ReviewControllerTest` |
| IT-WSH-01 | `wishlist.web.WishlistControllerTest`, `wishlist.web.WriterFollowControllerTest` |
| IT-CRT-01, IT-CRT-02 | `cart.CartControllerTest` |
| IT-CPN-01 | `coupon.CouponControllerTest` |
| IT-ORD-01 / 02 / 03 | `order.CheckoutControllerTest` + `order.OrderControllerTest` / `order.OrderControllerTest` / `order.AdminOrderControllerTest` |
| IT-PAY-01 | `payment.PaymentControllerTest` |
| IT-WAL-01 | `wallet.WalletControllerTest` |
| IT-SHP-01 | `shipping.ShippingControllerTest` |
| IT-SEC-01 | `security.SecurityMatrixTest`, `common.exception.GlobalExceptionHandlerTest` |
| Seed / mapping | `common.SeedDataTest`, `common.mapper.BookMapperTest`, `BookstoreApiApplicationTests` |
| JT-01..11 | see §4 (`it.*JourneyTest`) |

### 6.2 FR → tests

| FR | Tests (classes) | Smoke |
|---|---|---|
| FR-01 register | `AuthControllerTest`, `WalletControllerTest`, `PurchaseJourneyTest` | S05–S06 |
| FR-02 login | `AuthControllerTest`, `LogoutJourneyTest` | S18 |
| FR-03 logout | `JwtServiceTest`, `AuthControllerTest`, `LogoutJourneyTest` | S24, D14 |
| FR-04 profile | `AuthControllerTest` | S05b, D09 |
| FR-05 guest browse | `SecurityMatrixTest`, `CategoryControllerTest`, `BookSearchControllerTest`, `BookDetailControllerTest`, `RelatedAndSectionsControllerTest`, `AuthorAndPublisherControllerTest`, `EntitlementJourneyTest` | S02–S04 |
| FR-06 roles/ownership | `SecurityMatrixTest`, `AddressControllerTest`, `OrderControllerTest`, `PaymentControllerTest`, `AdminStoreControllerTest`, `FulfilmentJourneyTest`, `OrderAddressJourneyTest` | S22 |
| FR-07 addresses | `AddressControllerTest` | S07, D10 |
| FR-10 categories | `CategoryControllerTest` | S02 |
| FR-11 search/filter/sort | `BookSearchControllerTest` | S03 |
| FR-12 book detail | `BookDetailControllerTest`, `BookMapperTest` | S04 |
| FR-13 delivery date tag | `DeliveryEstimatorTest`, `BookDetailControllerTest` | — |
| FR-14 related/up-/cross-sell | `SectionServiceTest`, `RelatedAndSectionsControllerTest` | S04 |
| FR-15 recommended | `SectionServiceTest`, `RelatedAndSectionsControllerTest`, `FulfilmentJourneyTest` (JT-08) | — |
| FR-16 bestsellers | `SectionServiceTest`, `RelatedAndSectionsControllerTest` | S04 |
| FR-17 new launches | `RelatedAndSectionsControllerTest` | S04 |
| FR-18 writers | `AuthorAndPublisherControllerTest` | — |
| FR-19 publishers | `AuthorAndPublisherControllerTest` | — |
| FR-20 My Writers | `WriterFollowControllerTest` | — |
| FR-21 entitlement | `BookSearchControllerTest`, `BookDetailControllerTest`, `EntitlementJourneyTest` (JT-07) | — |
| FR-25..28 reviews | `RatingCalculatorTest`, `ReviewControllerTest`, `ReviewJourneyTest` (JT-09) | S17, D11 |
| FR-30 wishlist | `WishlistControllerTest` | S08a, D12 |
| FR-35..39 cart | `CartServiceTest`, `CartControllerTest` | S08, S12, S21b, D13 |
| FR-40 buy again | `CartControllerTest`, `FulfilmentJourneyTest` (JT-08) | S21 |
| FR-45, FR-46 coupons | `CouponEvaluatorTest`, `CouponControllerTest`, `PurchaseJourneyTest`, `FulfilmentJourneyTest` | S09, D08 |
| FR-50 checkout preview | `PricingCalculatorTest`, `CheckoutControllerTest`, `PurchaseJourneyTest`, `PaymentJourneyTest` | S10 |
| FR-51 place order | `CheckoutControllerTest`, `PurchaseJourneyTest` (JT-01) | S11, D01 |
| FR-52, FR-53 history/detail | `OrderControllerTest`, `PurchaseJourneyTest` | S15 |
| FR-54 modify order | `OrderCommandServiceTest`, `OrderControllerTest`, `OrderAddressJourneyTest` (JT-10), `ShipmentServiceAddressChangeTest` | S12b, S15b, D06 |
| FR-55 cancel ≤48h | `OrderCommandServiceTest`, `OrderControllerTest`, `PurchaseJourneyTest` (JT-02, JT-03), `PaymentJourneyTest` (JT-06) | — |
| FR-56 return | `OrderCommandServiceTest`, `FulfilmentJourneyTest` (JT-05) | S19 |
| FR-57 confirmation | `OrderControllerTest`, `PurchaseJourneyTest` (JT-01) | S15 |
| FR-58 admin orders | `OrderStatusTest`, `OrderStatusServiceTest`, `AdminOrderControllerTest`, `FulfilmentJourneyTest` (JT-05) | S18, D02 |
| FR-60..62 payments | `SimulatedPaymentGatewayTest`, `PaymentServiceTest`, `PaymentControllerTest`, `PaymentJourneyTest` (JT-04), `OrderAddressJourneyTest` (JT-10c) | S13–S14, D03 |
| FR-63 refunds | `PurchaseJourneyTest` (JT-02), `FulfilmentJourneyTest` (JT-05), `PaymentJourneyTest` (JT-06) | S19, D05 |
| FR-64 wallet | `WalletControllerTest`, `PaymentJourneyTest` (JT-04, JT-06) | S06 |
| FR-65 gift points | `PricingCalculatorTest`, `GiftPointServiceTest`, `PurchaseJourneyTest`, `FulfilmentJourneyTest` | S16, S20, D07 |
| FR-70 shipping quote | `DeliveryEstimatorTest`, `ShippingControllerTest` | — |
| FR-71 shipments/tracking | `ShippingControllerTest`, `PurchaseJourneyTest`, `OrderAddressJourneyTest` | S15, S15b, S18, D06 |
| FR-72 return shipment | `ShippingControllerTest`, `FulfilmentJourneyTest` (JT-05) | S19, D06 |
| FR-80..82 store admin/policy | `StorePolicyControllerTest`, `AdminStoreControllerTest` | — |
| FR-83, FR-84 catalog admin | `AdminBookControllerTest`, `AdminMasterDataControllerTest` | — |
| FR-85 coupon admin | `CouponControllerTest` | — |
| FR-90 OpenAPI/Swagger | `SecurityMatrixTest` (`/v3/api-docs` public), `scripts/check-spec-conformance.py` | — |
| FR-91 health | `SecurityMatrixTest` | S01 |
| FR-92 schema + seed | `SeedDataTest` | D15 (re-run / restart: no duplicate seed rows) |
| NFR-02 payment data | `UtilitiesTest`, `PaymentControllerTest` | D03, D04 |
| NFR-04 error contract | every controller test, `GlobalExceptionHandlerTest`, journeys (`expectProblem`) | S22–S23 |
| NFR-05 consistency | `PurchaseJourneyTest` (JT-02: all side effects or none), `CheckoutControllerTest` (stock conditional update) | — |
| NFR-06 money/time | `PricingCalculatorTest`, `DeliveryEstimatorTest`, `OrderCommandServiceTest` | — |

## 7. Defect handling

Failures found by WP-Test/WP-QA are logged in the PR description (ID, endpoint, expected vs actual, FR) and routed to the owning WP per the ownership table in 03 §4; the owning agent fixes it in its files only.
