# 05 — Test Report (WP-Test)

Date: 2026-12-06 · Branch: `feature/api-implementation` · JDK 17, Spring Boot 4.0.10 · PostgreSQL 16 (`bookworm-postgres`, :5434)

## 1. Summary

| Check | Command | Result |
|---|---|---|
| Build + all automated tests (H2) | `cd bookstore-api && ./mvnw clean install` | **BUILD SUCCESS — 316 tests, 0 failures, 0 errors, 0 skipped** |
| Spec conformance (running app vs `docs/openapi.yaml`) | `python3 scripts/check-spec-conformance.py` | **99/99 operations matched, success codes identical, 0 warnings** (18 mismatches found and fixed, §4) |
| Smoke test on real PostgreSQL, fresh schema | `scripts/smoke-test.sh` | **PASS — 29 API steps + 15 DB checks (44 PASS lines)** |
| Smoke re-run after app restart (same DB) | `scripts/smoke-test.sh` | PASS; seed counts unchanged (26 books, 23 categories, 4 coupons, 2 seed users) |

Test count history: 256 at hand-over → +15 journey tests, +3 shipment unit tests → +42 module tests that existed but had never
been executed (defect D-03) = **316**.

| Layer | Classes | Tests |
|---|---|---|
| Unit (pricing, coupons, delivery, utils, JWT, order rules, gateway, payment, points, rating, cart, sections, mapper, error handler, shipment re-route) | 17 | 92 |
| Module integration (MockMvc + H2: controller classes, `SecurityMatrixTest`, `SeedDataTest`, context test) | 25 | 209 |
| Cross-module journeys (`it`, own H2 DB) | 7 | 15 |
| **Total** | **49** | **316** |

## 2. Journey tests (JT-01..JT-11)

All in `bookstore-api/src/test/java/com/bookworm/bookstore/it/`. Real HTTP flows through MockMvc with real JWTs from
`/auth/register` and `/auth/login`; side effects (stock, copies sold, coupon usage, point ledger, shipments) read back with
JDBC. `@JourneyTest` runs them on a separate in-memory database so their committed, paid-this-month orders cannot change
the absolute expectations of module tests (e.g. "Bestsellers this Month" in `RelatedAndSectionsControllerTest`).
Journeys that advance the `MutableClock` past the 60-minute token lifetime log in again.

| ID | Test | Result |
|---|---|---|
| JT-01 happy purchase (worked example 417.90, ETA 2026-12-10, points 50→0→4, coupon +1) | `PurchaseJourneyTest.happyPurchase` | pass |
| JT-02 cancel ≤ 48 h: refund ORIGINAL_METHOD, RESTORE 50 / REVERSAL 4, stock/copies/coupon restored, shipment CANCELLED | `PurchaseJourneyTest.cancelWithinWindowRefundsEverything` | pass |
| JT-03 cancel at +49 h → 422 `CANCELLATION_WINDOW_EXPIRED`, nothing changed | `PurchaseJourneyTest.cancelAfterWindowRejected` | pass |
| JT-04 declined card, declined UPI, empty wallet, top-up, wallet success; 4 attempts newest first | `PaymentJourneyTest.failedPaymentsThenRetry` | pass |
| JT-05 SHIPPED → DELIVERED → return → RETURNED; refund, stock, points; coupon stays consumed; return window 7 d | `FulfilmentJourneyTest.fulfilmentAndReturn`, `.returnAfterWindowRejected` | pass |
| JT-06 eBook 103.95 paid from wallet, cancelled → refund to wallet (500.00), DIGITAL shipment cancelled | `PaymentJourneyTest.walletPaymentCancelledRefundsToWallet` | pass |
| JT-07 guest vs members-only books; member buys the Collector's Edition | `EntitlementJourneyTest.membersOnlyBooks` | pass |
| JT-08 buy it again refills the cart; recommendations exclude purchased books | `FulfilmentJourneyTest.buyAgainAndRecommendations` | pass |
| JT-09 review before purchase unverified, after payment verified; rating deltas | `ReviewJourneyTest.verifiedPurchaseReviews` | pass |
| JT-10 address change re-prices unpaid order (30 → 80); after payment same-charge change only | `OrderAddressJourneyTest.modifyOrderAddress` | pass |
| JT-10b address change after confirmation re-routes the shipment (D-02) | `OrderAddressJourneyTest.addressChangeAfterConfirmationReroutesShipment` | pass |
| JT-10c re-price between payment initiate and complete charges the new total (D-01) | `OrderAddressJourneyTest.addressChangeBetweenInitiateAndComplete` | pass |
| JT-11 logout revokes the token everywhere; re-login; token expiry at 60 min | `LogoutJourneyTest.logoutRevokesToken`, `.tokenExpires` | pass |

## 3. FR coverage

Every FR and NFR listed in `docs/04-test-plan.md` §6.2 maps to at least one passing automated test class; 34 of the 47
rows are additionally exercised by the PostgreSQL smoke script. FRs covered only by automated tests (no smoke step):
FR-13, FR-15, FR-18..21, FR-55, FR-70, FR-80..85 and NFR-05/06 — all have module and/or journey tests.

The smoke script exercises every HTTP verb against PostgreSQL and verifies persistence: GET (catalogue, cart, wallet,
orders, shipments, tracking), POST (register, addresses, wishlist, cart, coupon validation, preview, order, payments,
review, return, buy-again, logout), PUT (`/auth/me`, `/addresses/{id}`, `/cart/items/{id}`, `/reviews/{id}`),
PATCH (`/orders/{id}/address` twice, `/admin/orders/{id}/status` ×3), DELETE (`/addresses/{id}`, `/wishlist/{id}`,
`/cart/items/{id}`, `/cart`).

## 4. Defects found and fixed

| ID | Severity | Area | Finding | Fix | Regression test |
|---|---|---|---|---|---|
| D-01 | **High** | Payments × order address (FR-54/60) | A payment's amount is fixed at `POST /payments`. `PATCH /orders/{id}/address` can then re-price a PENDING_PAYMENT order (e.g. LOCAL 30 → NATIONAL 80). Completing the stale INITIATED payment charged 186.45 and **confirmed an order whose total is 236.45**; a later refund also used the lower amount. Reproduced on PostgreSQL. | `PaymentService.complete` re-syncs the (not yet charged) payment amount to the order's current total before charging (logged). | JT-10c |
| D-02 | Medium | Shipping × order address (known gap) | After `PATCH /orders/{id}/address` on a CONFIRMED order the existing FORWARD shipment kept the old destination pincode, zone and ETA (and the return pickup would be created from the new address while the forward one pointed at the old). | New `common.events.OrderAddressChangedEvent` published by `OrderCommandService.changeAddress`; `ShipmentEventListener` → `ShipmentService.onOrderAddressChanged` updates a CREATED forward shipment (pincode, zone, carrier, ETA); dispatched/closed shipments are left alone. | `ShipmentServiceAddressChangeTest` (3), JT-10, JT-10b, smoke S15b + D06 |
| D-03 | **High** (test process) | Test suite | 5 module test classes were named `*IT` (`AuthControllerIT`, `AddressControllerIT`, `ReviewControllerIT`, `WishlistControllerIT`, `WriterFollowControllerIT`) — Surefire's default includes only `*Test`/`*Tests`/`Test*`/`*TestCase`, so **42 tests (IT-AUTH-01, IT-ADDR-01, IT-REV-01, IT-WSH-01) had never run** in `./mvnw clean install`. | Renamed to `*ControllerTest` (test plan rule 1.1.6). All 42 pass. | themselves |
| D-04 | Low | OpenAPI (FR-90) | 18 operations returning `ResponseEntity.created(...)`/`noContent()` were published in `/v3/api-docs` as `200` while the contract (and the runtime) use `201`/`204`: POST `/addresses`, `/orders`, `/payments`, `/books/{id}/reviews`, `/admin/{stores,stores/{id}/catalogs,books,categories,authors,publishers,coupons}`; DELETE `/cart`, `/admin/{catalogs,books,categories,authors,publishers,coupons}/{id}`. The **spec was right**, the generated docs were wrong. | `@ResponseStatus(CREATED/NO_CONTENT)` on those handlers (runtime status unchanged — `ResponseEntity` still sets it). | `check-spec-conformance.py` (0 mismatches) |
| D-05 | Low (doc) | Test plan §5 S03 | Expected first self-help book by price "Joy of Minimalism 149"; the seed deliberately also links "Meditations for the Modern Mind" (129) to self-help, so it is first (5 books, as 03 WP2 acceptance says). | Test plan corrected (doc was wrong, not the code). | smoke S03 |

No open defect of severity High.

## 5. Observations (not changed — product decisions or by design)

1. **Unknown route / wrong method as guest → 401**, not 404/405 (`anyRequest().authenticated()` runs before dispatch). With a token the normal 404/405 problem responses are returned. Common Spring Security behaviour; acceptable.
2. **"Bestsellers this Month" counts RETURNED orders** (03 WP2 defines paid statuses as `OrderStatus.isPaid()`, which includes RETURN_REQUESTED/RETURNED), while `copiesSold` is decremented on return. Consistent with the plan as written; flagged for a product decision.
3. **Review `verifiedPurchase` is computed only on create** — a review written before buying stays unverified after an edit.
4. **INITIATED payments never expire**; on a cancelled order they stay INITIATED (they can no longer be completed: 422).
5. `page < 0` and `size > 100` are clamped instead of rejected (documented in `PageRequests`).

## 6. Conformance script

`bookstore-api/scripts/check-spec-conformance.py [--api-docs URL|file] [--spec docs/openapi.yaml]` (python3 + PyYAML).
Compares operations (method + path relative to `/api/v1`, path-variable names ignored), requires the app's 2xx codes to be
a non-empty subset of the spec's (the spec may document alternatives such as `200|201` for `POST /wishlist`), and warns on
path/query parameter name differences. Exit 0 = conformant, 1 = mismatches, 2 = input unreadable.

## 7. How to reproduce

```bash
cd bookstore-api
./mvnw clean install                                   # 316 tests on H2, no Docker needed

# optional: start from an empty schema (only the bookworm DB of the bookworm-postgres container)
docker exec bookworm-postgres psql -U bookworm -d bookworm -c 'DROP SCHEMA public CASCADE; CREATE SCHEMA public;'
java -jar target/bookstore-api-0.0.1-SNAPSHOT.jar &     # or ./mvnw spring-boot:run
python3 scripts/check-spec-conformance.py               # spec parity
scripts/smoke-test.sh                                    # end-to-end + DB checks; safe to re-run
```

## 8. Files changed by WP-Test

* New tests: `it/JourneyTest`, `it/JourneySupport`, `it/{Purchase,Payment,Fulfilment,Entitlement,Review,OrderAddress,Logout}JourneyTest`, `shipping/ShipmentServiceAddressChangeTest`.
* Renamed: `user/web/{Auth,Address}ControllerIT` → `…ControllerTest`, `review/web/ReviewControllerIT` → `ReviewControllerTest`, `wishlist/web/{Wishlist,WriterFollow}ControllerIT` → `…ControllerTest`.
* Production: `common/events/OrderAddressChangedEvent` (new), `order/service/OrderCommandService`, `shipping/listener/ShipmentEventListener`, `shipping/service/ShipmentService`, `payment/service/PaymentService`, 12 controllers (`@ResponseStatus`); `order/service/OrderCommandServiceTest` (constructor).
* Scripts: `bookstore-api/scripts/smoke-test.sh`, `bookstore-api/scripts/check-spec-conformance.py`.
* Docs: `docs/04-test-plan.md` (§1, §4 class mapping, §5 corrected S03 + extra steps, §6 traceability by class), this report.
