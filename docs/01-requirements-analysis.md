# 01 — Requirements Analysis: Book Worm e-Bookstore Backend

| Item | Value |
|---|---|
| Product | **Book Worm** — online store to view, browse and purchase books |
| Deliverable | REST backend `bookstore-api` (Spring Boot 4.0.x, Java 17, Maven, PostgreSQL 16) |
| Base path | `/api/v1` |
| Source inputs | Client PPT "AI Specialist Capstone" (slides 3–12): 12-step customer journey, architecture capability map, 5 wireframes (Catalogue, Product detail, Cart/Checkout, Payment, Confirmation) |
| Status | Baseline v1.0 — this document, `02-data-model.md`, `openapi.yaml`, `03-implementation-plan.md` and `04-test-plan.md` are the contract for implementation agents |

---

## 1. Scope summary

The backend exposes the capabilities a web/mobile front-end needs to reproduce the five wireframes and the 12-step journey:

```
Guest ──────────────────────────────► Home (catalogue, sections, search)
Registered user ─► Login ─► Home ─► Browse ─► Product ─► Add to Cart ─► Address ─► Checkout
                                    ─► Payment (Card / UPI / Wallet, redeem gift points)
                                    ─► Confirmation ─► Shipment ─► (Cancel ≤48h | Return ≤7d after delivery)
```

Capability map (from the architecture slide) → backend modules:

| Capability (PPT) | Module / package | Work package |
|---|---|---|
| Member: Guest/Registered, Login & Logout, Role & Entitlement | `user`, `security` | WP0, WP1 |
| Store: create stores, catalogs, store policies | `store`, `admin` | WP3 |
| Catalog: browse by entitlement, by category & brand, recommendations, up-sell & cross-sell | `catalog` | WP2 (read), WP3 (admin) |
| Order: create/modify, checkout, confirm/cancel/return, history, gift points, coupons | `order`, `cart`, `coupon` | WP5, WP6 |
| Payment: processing via gateway (simulated), refunds, confirmation, gift & wallet | `payment`, `wallet` | WP7 |
| Shipping: rate calculation, approximate delivery time, return shipment | `shipping` | WP8 |
| (Wireframe extras) Reviews, Wishlist, My Writers | `review`, `wishlist` | WP4 |

---

## 2. Actors and roles

| Role | How obtained | Can do |
|---|---|---|
| **GUEST** | No / no valid bearer token (anonymous) | Browse categories, books (only `PUBLIC` catalogs), book detail, reviews list, authors, publishers, home sections (non-personalised), store policy, coupon list, shipping quote/estimate, register, login |
| **CUSTOMER** | `POST /auth/register` (default role) | Everything a guest can + members-only catalogs, personalised recommendations, reviews (write), wishlist, My Writers, cart, addresses, coupons validate, checkout, orders, payments, wallet & gift points, shipment tracking |
| **ADMIN** | Seeded (`admin@bookworm.in`); no self-registration | Everything + `/api/v1/admin/**`: stores, catalogs, store policies, books/categories/authors/publishers CRUD, coupons CRUD, order list and status transitions, delete any review |

Role is a single value per user (`CUSTOMER` or `ADMIN`); `GUEST` is not persisted. JWT carries `roles` claim → Spring authorities `ROLE_CUSTOMER` / `ROLE_ADMIN`.

---

## 3. Functional requirements

Trace columns: **J** = journey step number from slide 3 (1–12); **W** = wireframe (CAT = Catalogue/Home, PDP = Product detail, CART = Cart & checkout, PAY = Payment, CONF = Confirmation); **A** = architecture capability slide.

### 3.1 Member / identity (WP1)

| ID | Requirement | Trace |
|---|---|---|
| FR-01 | A visitor can register with email (unique, case-insensitive), password (8–64 chars, ≥1 letter and ≥1 digit), first name, last name and optional 10-digit Indian mobile number. Role = CUSTOMER. On registration a wallet is created with balance ₹0.00 and the **welcome bonus** of gift points (policy, default 50). Response returns a JWT (auto-login). | J1, J2, A-Member |
| FR-02 | A registered user can log in with email + password and receives a bearer JWT (HS256, 60-minute expiry) plus a profile summary. Wrong credentials → 401 `INVALID_CREDENTIALS` (same message for unknown email and wrong password). Disabled user → 401. | J1, J2 |
| FR-03 | A logged-in user can log out; the token's `jti` is revoked and any further use of it returns 401. | A-Member (Logout) |
| FR-04 | A logged-in user can read (`GET /auth/me`) and update (`PUT /auth/me`: first name, last name, phone) their profile. | J2, W-CAT (profile icon) |
| FR-05 | Guests can use all public browse endpoints without a token (guest path straight to Home). | A-Member (Guest), flow slide |
| FR-06 | Role-based access: `/admin/**` requires ADMIN; customer endpoints require an authenticated user; ownership is enforced (a customer only sees own cart, orders, addresses, payments, wallet). Access to another user's resource returns **404** (not 403) to avoid leaking existence. | A-Member (Role & Entitlement) |
| FR-07 | Address book: a customer can list, create, read, update, delete addresses and mark one as default. Fields per wireframe: first name, last name, address line 1, line 2 (optional), city, state, 6-digit PIN (`^[1-9][0-9]{5}$`), country (always `India`), phone (10 digits `^[6-9][0-9]{9}$`, displayed with `+91`), email (optional). First address becomes default automatically; deleting the default promotes the most recently created remaining address. "Use Saved Address" = choose an existing `addressId` at checkout. | J9, W-CART |

### 3.2 Catalog (WP2 read, WP3 admin)

| ID | Requirement | Trace |
|---|---|---|
| FR-10 | List categories (flat list ordered by `sortOrder`, each with `parentId`, `showInMenu`, `bookCount`). The sidebar shows the 19 `showInMenu=true` categories of the wireframe; "All" is the absence of a category filter. `Fiction` and `Non-Fiction` are parent (tag/breadcrumb) categories; `Thriller` and `Horror` are tag-only categories. | J3, J5, W-CAT |
| FR-11 | Search / filter / sort / paginate books: `q` (case-insensitive match on title, author name, short description), `category` (slug; includes child categories), `authorId`, `publisherId`, `language`, `format` (multi: PAPERBACK, HARDCOVER, EBOOK), `minPrice`, `maxPrice`, `minRating`, `inStock`; sort `relevance` (default), `price_asc`, `price_desc`, `rating`, `newest`, `bestselling`; `page` (0-based), `size` (default 20, max 100). Only active books in catalogs the caller is entitled to. | J3, J5, W-CAT (search, Language, Format, Price Range, Sort by) |
| FR-12 | Book detail returns: title, author (id, name, bio, photo — "About the writer"), short + long description, publisher ("Published by"), format, language, page count, ISBN, price (INR), stock availability, rating average + count ("Rating"), copies sold ("Sells — 145 copies sold"), published date, front & back cover URLs, category tags, breadcrumb (Home / Non-Fiction / Self Help), delivery days and estimated delivery date. | J7, W-PDP |
| FR-13 | Every book card and detail carries a **tentative delivery date** ("Delivery by Mon, 21 Jul") computed by the shared delivery estimator (see §6 BR-SHP). | J7, W-CAT, W-PDP |
| FR-14 | Related products for a book: `relatedReads` (same author or sharing a leaf category), `upSell` (same primary category, price > this book's and ≤ 2× it, best-rated first), `crossSell` ("bought together": books co-occurring in paid orders; fallback same parent category, different author). Each list excludes the book itself, max `limit` (default 4). | J7, W-PDP (Related Reads), A-Catalog (up-sell & cross-sell) |
| FR-15 | "Recommended for You": personalised for authenticated users from order history (+ wishlist + followed writers) — books by the same authors or in the same leaf categories as purchased books, excluding already purchased; fallback to top-rated. Guests get top-rated. | J2, W-CAT, A-Catalog |
| FR-16 | "Bestsellers this Month": books ranked by quantity sold in paid orders confirmed in the current calendar month (Asia/Kolkata); filled up with all-time `copiesSold` ranking. | W-CAT |
| FR-17 | "New Launches": books published in the last 90 days, newest first; filled up with newest overall. | W-CAT |
| FR-18 | Browse writers ("brands" for books): list/search authors, author detail (bio, photo, book count, follower count), author's books (paginated). | J6, W-CAT (author links), A-Catalog (by brand) |
| FR-19 | Browse publishers: list, detail, publisher's books (paginated). | J6, W-PDP ("Published by") |
| FR-20 | "My Writers": a customer can follow/unfollow authors, list followed authors and list books by followed authors. | W-CAT (top nav "My Writers") |
| FR-21 | Catalog entitlement: each book belongs to a catalog with visibility `PUBLIC` or `MEMBERS_ONLY`. Guests never see members-only books (lists exclude them, detail returns 404). Inactive books/catalogs are invisible to non-admins. | A-Catalog (Browse catalog by entitlement) |

### 3.3 Reviews, wishlist (WP4)

| ID | Requirement | Trace |
|---|---|---|
| FR-25 | Anyone can list a book's reviews (newest first, paginated) showing reviewer display name (`FirstName L.`), stars, text, verified-purchase flag, date. | W-PDP (Reviews) |
| FR-26 | A customer can submit one review per book: rating 1–5 (required), comment ≤100 characters (optional, trimmed). Second review for the same book → 409 `DUPLICATE_REVIEW`. `verifiedPurchase` = the user has an order containing the book with status CONFIRMED, SHIPPED or DELIVERED. | W-PDP (Leave your review 0/100, stars, Submit) |
| FR-27 | A customer can edit/delete own review; an admin can delete any review. | W-PDP |
| FR-28 | Book `ratingAverage` (2 decimals) and `ratingCount` are recalculated whenever a review is created, updated or deleted. | W-PDP (Rating stars) |
| FR-30 | Wishlist: list (with book summaries), add (idempotent), remove. | W-CAT ("My Wishlist"), W-PDP ("Add to Wishlist") |

### 3.4 Cart & coupons (WP5)

| ID | Requirement | Trace |
|---|---|---|
| FR-35 | View basket: items (book summary, unit price, quantity, line total, stock availability), total quantity (cart badge), and a price summary (price for N items, tax, delivery charges, total) using the pricing rules. `GET /cart/count` returns the badge count. | J8, W-CART, W-CAT (cart badge) |
| FR-36 | Add a book to the basket (quantity default 1; adding an existing book increases quantity). | J8, W-PDP ("Add to Cart") |
| FR-37 | Update quantity (the +/- control) to 1–10; must not exceed stock; eBooks max 1. | W-CART |
| FR-38 | Remove a line from the basket. | W-CART |
| FR-39 | Clear the basket. | W-CART |
| FR-40 | "Buy It Again": add all still-available items of a past order to the basket; response lists added and skipped items with reasons. | J2 (Order history with Buy It Again) |
| FR-45 | List currently valid public coupons. | W-CART ("Apply Coupon") |
| FR-46 | Validate a coupon code against the caller's current cart and return the discount it would give (or why it is invalid). | W-CART ("Apply Coupon", "Discount") , A-Order (coupons) |

### 3.5 Checkout & orders (WP6)

| ID | Requirement | Trace |
|---|---|---|
| FR-50 | Checkout preview: given `addressId`, optional `couponCode`, optional `redeemPoints`, return the full price breakdown (price, coupon discount, points discount, tax, delivery charge, total), shipping zone, estimated delivery date, available and max-redeemable points. No side effects. | J9, J10, W-CART (Grand Total) |
| FR-51 | Place order from the cart: validates cart non-empty, stock, address ownership, coupon, points; snapshots item prices/titles and the delivery address; reserves stock; records coupon redemption; debits redeemed points; clears the cart; status `PENDING_PAYMENT`; returns order with `orderNumber` (`BW-yyyyMMdd-XXXXXX`). | J9, J10, A-Order (create order, checkout, redeem gift points, coupons) |
| FR-52 | Order history: paginated list of own orders (newest first, optional status filter) with item previews, totals, `canCancel`, `canReturn`. | J2, W-CAT ("My Orders") |
| FR-53 | Order detail incl. items, price breakdown, shipping address snapshot, status timeline, payment status, cancel/return deadlines. | J11, J12 |
| FR-54 | Modify order: change delivery address while `PENDING_PAYMENT` (amounts re-priced) or `CONFIRMED` (only if delivery charge does not change, else 422 `ADDRESS_CHANGE_REPRICES_ORDER`). | A-Order (modify order) |
| FR-55 | Cancel order: allowed only when status is `PENDING_PAYMENT` or `CONFIRMED` **and** now ≤ `placedAt + cancellationWindowHours` (48 h). Restores stock, releases coupon, restores redeemed points, reverses earned points, refunds the successful payment, cancels the shipment. Outside window → 422 `CANCELLATION_WINDOW_EXPIRED`; wrong status → 422 `INVALID_ORDER_STATE`. | J12 ("Cancel order within 48 hrs"), A-Order |
| FR-56 | Return order: allowed when status `DELIVERED` and now ≤ `deliveredAt + returnWindowDays` (7 d); reason required. Status → `RETURN_REQUESTED`, a return shipment is created; when admin marks `RETURNED`, stock is restored, payment refunded, earned points reversed and redeemed points restored. | A-Order (return), A-Shipping (return shipment), A-Payment (refund) |
| FR-57 | Purchase confirmation: for a paid order return the message **"Your purchase of the following reads is successful"**, the purchased items, total paid, payment method, transaction reference, estimated delivery date and points earned. | J12, W-CONF |
| FR-58 | Admin can list all orders (filter by status/user), view any order, and move it through the lifecycle (`SHIPPED`, `DELIVERED`, `CANCELLED`, `RETURNED`) with validation of allowed transitions. | A-Order (confirm), A-Shipping |

### 3.6 Payments, wallet, gift points (WP7)

| ID | Requirement | Trace |
|---|---|---|
| FR-60 | Initiate payment for an own `PENDING_PAYMENT` order choosing method `CREDIT_CARD`, `DEBIT_CARD`, `UPI` or `WALLET`; returns payment id and **payable amount** (= order total). | J10, W-PAY ("Complete Payment — Payable Amount", tabs) |
| FR-61 | Complete payment with method details (simulated gateway): Card — number (13–19 digits, Luhn-valid), name on card, CVV (3 digits), expiry `MM/YYYY` not in the past; UPI — UPI id `name@handle`; Wallet — no details, wallet balance debited. Result `SUCCESS` or `FAILED` with reason; on success the order becomes `CONFIRMED`. Only masked card data (last 4, network) is stored; CVV and full PAN are never persisted or logged. | J10, J11, W-PAY |
| FR-62 | Get payment status; list payments of an order (with refunds). | J11 |
| FR-63 | Refunds are automatic on cancellation (of a paid order) and on admin-confirmed return: full order amount; WALLET payments refunded to wallet, card/UPI refunded to original method (simulated). Payment status → `REFUNDED`. | A-Payment (refund processing) |
| FR-64 | Wallet: view balance + gift points, simulated top-up (₹1–₹50,000 per call), transaction history. | J10 (Wallet tab), A-Payment (gift & wallet) |
| FR-65 | Gift points: earn on confirmed orders, redeem at checkout, full ledger with running balance; reversal on cancel/return. | J10 ("Redeem gift points"), A-Order |

### 3.7 Shipping (WP8)

| ID | Requirement | Trace |
|---|---|---|
| FR-70 | Shipping quote: for a PIN code and a list of items (or the caller's cart when items omitted and authenticated) return zone, delivery charge (after free-delivery rule), estimated delivery date and carrier. Single-book estimate endpoint for PDP. Public. | J7, A-Shipping (rate calculation, approximate delivery time) |
| FR-71 | A forward shipment (carrier, tracking number, ETA) is created automatically when an order is confirmed and kept in sync with order status (SHIPPED → IN_TRANSIT, DELIVERED, CANCELLED). Customer can list shipments of own order and track by tracking number. | A-Shipping, J11 |
| FR-72 | A return shipment (pickup) is created when a return is requested and marked delivered (back to warehouse) when the order is `RETURNED`. | A-Shipping (return shipment) |

### 3.8 Store administration (WP3)

| ID | Requirement | Trace |
|---|---|---|
| FR-80 | Admin can list/create/update stores (code, name, description, active). Exactly one store is the **default** store whose policy drives pricing. | A-Store (Create stores) |
| FR-81 | Admin can list/create/update/delete catalogs of a store (name, slug, description, visibility PUBLIC/MEMBERS_ONLY, active). Delete only if empty (409 `CATALOG_NOT_EMPTY`). | A-Store (Create catalogs) |
| FR-82 | Admin can read/update the store policy (cancellation window hours, return window days, free-delivery threshold, tax %, delivery charges per zone, points earn/redeem settings, welcome bonus, max quantity per item, warehouse PIN). Anyone can read the default store policy (`GET /store/policy`). | A-Store (Create store policies) |
| FR-83 | Admin book management: list all (incl. inactive), create, read, update, soft-delete (active=false), set stock. ISBN unique (409). | A-Catalog |
| FR-84 | Admin CRUD for categories, authors, publishers. Delete blocked with 409 when referenced by books (or child categories). Slugs unique and auto-generated from name when omitted. | A-Catalog |
| FR-85 | Admin CRUD for coupons (code, type PERCENT/FLAT, value, max discount, min order, validity window, total & per-user limits, active). Delete = deactivate. | A-Order (coupons) |

### 3.9 Platform

| ID | Requirement | Trace |
|---|---|---|
| FR-90 | OpenAPI 3 spec (`docs/openapi.yaml`) is the API contract; the running app serves Swagger UI at `/swagger-ui.html` and generated docs at `/v3/api-docs` (springdoc). | PPT step 3, step 9 (PR with API docs) |
| FR-91 | Health endpoint `/actuator/health` public. | PPT step 7 (verify app starts) |
| FR-92 | Database schema and seed data are created automatically on startup (`schema.sql` + `data.sql`, idempotent), seeding the 19 sidebar categories + tag categories, ≥20 sample books mirroring the wireframe titles, authors, publishers, default store/policy/catalogs, coupons, an admin and a demo customer. | PPT step 6–8 (verify data in DB) |

---

## 4. Non-functional requirements

| ID | Category | Requirement |
|---|---|---|
| NFR-01 | Security | Passwords hashed with BCrypt (strength 10). Stateless JWT (HS256) signed with a ≥256-bit secret from `BOOKWORM_JWT_SECRET` (dev default in properties). Token expiry 60 min, issuer `bookworm-api`. CSRF disabled (stateless API), sessions `STATELESS`. CORS allows `http://localhost:3000` and `http://localhost:5173` (configurable). |
| NFR-02 | Payment data | Never persist or log full card number or CVV. Store `card_last4`, `card_network`, masked `XXXX-XXXX-XXXX-1234`, masked UPI id (`ri****@okaxis`). |
| NFR-03 | Validation | All request bodies validated with Jakarta Bean Validation; violations → 400 ProblemDetail with `errors[]` (`field`, `message`). |
| NFR-04 | Error contract | Every error is RFC 7807 `application/problem+json` with extra properties `code` (stable machine code, see §7) and `timestamp`. Includes 401/403 from Spring Security. |
| NFR-05 | Consistency | Each state-changing use case runs in one DB transaction; cross-module reactions are synchronous Spring events inside the same transaction (all-or-nothing). Stock decrement is a conditional update (`stock_quantity >= :qty`) to avoid overselling; orders and wallets use optimistic locking (`version`). |
| NFR-06 | Money & time | Money is `BigDecimal` / `NUMERIC(10,2)` in INR, rounding `HALF_UP` to 2 decimals at each documented step. Timestamps stored as `TIMESTAMP WITH TIME ZONE` (`Instant`, UTC). Business dates (delivery date, "this month", windows) computed in `Asia/Kolkata` via an injectable `java.time.Clock`. |
| NFR-07 | Performance | p95 < 300 ms for catalog search on the seed + 1,000 books on a laptop; all list endpoints paginated (max page size 100); indexes on FK and filter columns. |
| NFR-08 | Portability | Runs with `./mvnw spring-boot:run` against PostgreSQL at `localhost:5434` (db/user/password `bookworm`), all values overridable via env vars (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `BOOKWORM_JWT_SECRET`, `SERVER_PORT`). Tests run with H2 (PostgreSQL mode) without Docker. |
| NFR-09 | Maintainability | Layering controller → service → repository; DTOs are Java records; no Lombok/MapStruct/Flyway/Liquibase; one package per bounded context; constructor injection only. |
| NFR-10 | Observability | Actuator `health` and `info` exposed; request-level logging at INFO for state changes (order placed, payment result, status change) without PII beyond ids. |
| NFR-11 | Testability | ≥ 1 unit test per business rule (BR-xx), web-slice tests for every controller, end-to-end integration test of the purchase journey on H2, curl smoke script against real PostgreSQL. `./mvnw clean verify` green. |
| NFR-12 | Documentation | `openapi.yaml` validates; Swagger UI reachable; README with run instructions; PR from `feature/api-implementation` to `main` containing API docs. |

---

## 5. Pricing and business rules (decided — wireframe numbers are mock data)

All configurable values live in `store_policies` of the default store; defaults shown.

| ID | Rule |
|---|---|
| BR-PRC-1 | **Subtotal** = Σ(unit price × quantity) of cart lines (unit price = current book price; snapshot at order placement). |
| BR-PRC-2 | **Coupon discount** (optional, one coupon per order) computed on subtotal: `FLAT` → `value`; `PERCENT` → `subtotal × value / 100` rounded HALF_UP, capped at `max_discount` if set; never more than subtotal. Coupon must be active, `valid_from ≤ now ≤ valid_to`, subtotal ≥ `min_order_amount`, total uses < `usage_limit` (if set), user's uses < `per_user_limit`. |
| BR-PRC-3 | **Gift points redemption**: 1 point = ₹1.00 (`point_value`). Max redeemable = `floor((subtotal − couponDiscount) × max_points_redeem_percent / 100)` (20%) and ≤ available balance. Requesting more → 422 `POINTS_REDEEM_LIMIT_EXCEEDED` / `POINTS_INSUFFICIENT`. Points are debited at order placement. |
| BR-PRC-4 | **Taxable amount** = subtotal − couponDiscount − pointsDiscount (≥ 0). |
| BR-PRC-5 | **Tax (GST)** = taxable × `tax_rate_percent` (5.00%) / 100, HALF_UP 2 dp. Delivery charge is not taxed. |
| BR-PRC-6 | **Delivery charge**: ₹0 if the order contains only eBooks; else ₹0 if **subtotal** ≥ `free_delivery_threshold` (₹499.00); else the zone charge: LOCAL ₹30, REGIONAL ₹50, NATIONAL ₹80. Cart view (no address yet) assumes REGIONAL. |
| BR-PRC-7 | **Total** = taxable + tax + delivery. |
| BR-PRC-8 | **Points earned** = `floor(total / 100) × points_earn_per_100` (1 point per ₹100) credited when the order is CONFIRMED (payment success). |
| BR-PRC-9 | Welcome bonus: 50 points at registration. |
| BR-CRT-1 | Quantity per line 1–10 (`max_qty_per_item`); eBook lines max 1; quantity must be ≤ current stock (eBooks have notional stock 9999). Inactive / non-entitled books cannot be added (404). |
| BR-ORD-1 | Order lifecycle: `PENDING_PAYMENT → CONFIRMED → SHIPPED → DELIVERED → RETURN_REQUESTED → RETURNED`; `PENDING_PAYMENT|CONFIRMED → CANCELLED`. Any other transition → 422 `INVALID_STATUS_TRANSITION`. |
| BR-ORD-2 | Cancellation window = 48 h from `placedAt` (customer). Admin may cancel `PENDING_PAYMENT`/`CONFIRMED` orders at any time. Shipped orders cannot be cancelled (use return). |
| BR-ORD-3 | Return window = 7 days from `deliveredAt`. |
| BR-ORD-4 | Stock is reserved (decremented) at placement and restored on cancel / return; `copies_sold` incremented on confirmation and decremented on cancel-after-confirm / return. Unpaid `PENDING_PAYMENT` orders do not auto-expire (out of scope); the customer can cancel them. |
| BR-ORD-5 | Coupon redemption is recorded at placement and released (usable again) on cancellation; not released on return. |
| BR-ORD-6 | On cancel/return: redeemed points restored; earned points reversed (clamped so balance never goes below 0). |
| BR-PAY-1 | Simulated gateway outcomes: card number `4000000000000002` (or any card ending `0002`) → FAILED "Card declined by issuer"; UPI id starting with `fail` → FAILED "UPI request declined"; WALLET with balance < amount → FAILED "Insufficient wallet balance"; everything else valid → SUCCESS. Failed payments can be retried by initiating a new payment. |
| BR-PAY-2 | A payment can be completed once (`INITIATED → SUCCESS|FAILED`); completing again → 409 `PAYMENT_ALREADY_COMPLETED`. Initiating for an order not `PENDING_PAYMENT` → 422 `INVALID_ORDER_STATE`. |
| BR-PAY-3 | Card network from first digit: 4 → VISA, 5 → MASTERCARD, 6 → RUPAY, 3 → AMEX, else OTHER. Transaction ref `TXN` + 12 uppercase alphanumerics; refund ref `RFD` + 12. |
| BR-SHP-1 | Zone from PIN vs warehouse PIN (`560001`): same first 3 digits → LOCAL (+0 days); same first digit → REGIONAL (+1 day); else NATIONAL (+2 days). |
| BR-SHP-2 | ETA = today (Asia/Kolkata) + max(`delivery_days`) of physical items + zone extra days; if it falls on a Sunday add 1 day. eBook-only → today. Book cards without a PIN use REGIONAL. |
| BR-SHP-3 | Tracking number `BWTRK` + 10 digits; carrier `BookWorm Express` (physical) or `DIGITAL` (eBook-only). Return pickup ETA = today + 3 days. |
| BR-ENT-1 | Members-only catalogs visible to CUSTOMER and ADMIN only; inactive books/catalogs visible to ADMIN only (admin endpoints). |
| BR-REV-1 | One review per user per book; comment ≤ 100 chars; rating 1–5. |

**Worked example** (seed data): Joy of Minimalism ₹149 × 1 + The Art of Focus ₹399 × 1 → subtotal ₹548.00; coupon `WELCOME100` (FLAT ₹100, min ₹499) → −₹100.00; redeem 50 points (max = floor(448 × 20%) = 89) → −₹50.00; taxable ₹398.00; GST 5% = ₹19.90; delivery ₹0 (548 ≥ 499); **total ₹417.90**; points earned on confirmation = 4.

---

## 6. Assumptions

1. Single currency INR, single country India; prices include no GST (GST added at checkout).
2. One active default store drives all policies; multi-store data exists for the "create stores" capability but storefront APIs always use the default store.
3. Each book row is one edition/format (paperback and hardcover of the same title are separate books).
4. Guests cannot hold a server-side cart (front-end keeps a local cart and pushes it after login via `POST /cart/items`).
5. "Brands" in the capability map = authors (My Writers) and publishers for a bookstore.
6. Payments are simulated synchronously in-process; no external gateway, no webhooks, no 3-D Secure.
7. Shipping carriers are simulated; admins drive SHIPPED/DELIVERED transitions.
8. JWT logout uses a server-side revocation table (`revoked_tokens`); no refresh tokens.
9. Images are referenced by URL only (no upload); seed uses `https://placehold.co/...` URLs.
10. Wireframe amounts (₹508/₹62/₹470/₹580) are inconsistent mock values and are superseded by §5.

## 7. Error codes (ProblemDetail `code`)

| HTTP | code |
|---|---|
| 400 | `VALIDATION_FAILED`, `MALFORMED_REQUEST` |
| 401 | `UNAUTHORIZED`, `INVALID_CREDENTIALS`, `TOKEN_REVOKED` |
| 403 | `FORBIDDEN` |
| 404 | `NOT_FOUND` |
| 409 | `EMAIL_ALREADY_REGISTERED`, `DUPLICATE_REVIEW`, `ISBN_ALREADY_EXISTS`, `SLUG_ALREADY_EXISTS`, `COUPON_CODE_EXISTS`, `PAYMENT_ALREADY_COMPLETED`, `RESOURCE_IN_USE`, `CATALOG_NOT_EMPTY`, `CONCURRENT_MODIFICATION` |
| 422 | `OUT_OF_STOCK`, `QUANTITY_LIMIT_EXCEEDED`, `CART_EMPTY`, `COUPON_INVALID`, `COUPON_EXPIRED`, `COUPON_MIN_ORDER_NOT_MET`, `COUPON_USAGE_EXCEEDED`, `POINTS_INSUFFICIENT`, `POINTS_REDEEM_LIMIT_EXCEEDED`, `INVALID_ORDER_STATE`, `INVALID_STATUS_TRANSITION`, `CANCELLATION_WINDOW_EXPIRED`, `RETURN_WINDOW_EXPIRED`, `ADDRESS_CHANGE_REPRICES_ORDER`, `PAYMENT_METHOD_DETAILS_REQUIRED` |
| 500 | `INTERNAL_ERROR` (no stack trace in body) |

## 8. Out of scope

Real payment gateway / PCI scope, refresh tokens / OAuth social login / password reset / email verification, email & SMS notifications, image upload, inventory per warehouse, multi-currency, partial cancellations/returns (whole order only), partial refunds, guest checkout, order auto-expiry jobs, full-text search engine, rate limiting, front-end UI, cloud deployment (optional, not required), Flyway/Liquibase, caching (Redis), messaging (Kafka).
