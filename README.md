# Book Worm - e-Bookstore Backend

REST backend for **Book Worm**, an Indian e-bookstore (physical books and eBooks). It was built as the capstone for *Applied AI Specialist - Cloud FullStack* using an **agentic, AI-assisted workflow**: requirements analysis, data model, OpenAPI contract, parallel implementation by work packages, tests, QA and a pull request. See [SDLC and AI-assisted workflow](#sdlc-and-ai-assisted-workflow).

- Base URL (local): `http://localhost:8080/api/v1`
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON (generated): <http://localhost:8080/v3/api-docs>
- Contract of record: [`docs/openapi.yaml`](docs/openapi.yaml)

## Contents

1. [Architecture](#architecture)
2. [Tech stack](#tech-stack)
3. [Features by customer journey](#features-by-customer-journey)
4. [Prerequisites](#prerequisites)
5. [Database setup](#database-setup)
6. [Build and run](#build-and-run)
7. [Seed accounts and sample data](#seed-accounts-and-sample-data)
8. [Simulated payments](#simulated-payments)
9. [Business rules summary](#business-rules-summary)
10. [Testing](#testing)
11. [Project structure](#project-structure)
12. [SDLC and AI-assisted workflow](#sdlc-and-ai-assisted-workflow)
13. [Documentation index](#documentation-index)

---

## Architecture

A modular monolith. Each feature is a package under `com.bookworm.bookstore` with its own `web` (controllers), `service`, `dto`, `domain` (JPA entities) and `repository` layers. Modules do **not** call each other's services; cross-module side effects (clear the cart after an order, confirm the order after a payment, create a wallet after registration, ...) go through Spring **application events**. This is what allowed the modules to be implemented in parallel.

### Module map

| Package | Responsibility |
|---|---|
| `config` | Clock (Asia/Kolkata), typed properties (`BookwormProperties`), OpenAPI metadata, CORS |
| `security` | Stateless JWT resource server, HMAC token issuing, revoked-token check, RFC 7807 401/403 handlers |
| `common` | Pricing (`PricingCalculator`, `CouponEvaluator`, `DeliveryEstimator`), error model (`ProblemDetail`), events, DTOs, utilities |
| `user` | Register, login, logout, profile, addresses |
| `catalog` | Categories, books (search, filter, sort), authors and publishers (brands), home sections, related books |
| `review`, `wishlist` | Reviews and ratings, wishlist, followed writers |
| `cart` | Cart, buy-again |
| `coupon` | Coupon listing and validation, admin coupon CRUD |
| `store` | Store policy (tax, delivery, points, windows) |
| `order` | Checkout preview, place order, lifecycle, cancel/return, confirmation, history |
| `payment` | Simulated gateway, payments, refunds |
| `wallet` | Wallet balance, top-up, gift points ledger |
| `shipping` | Delivery quote/estimate, shipments, tracking |
| `admin` | Admin CRUD for books, authors, publishers, categories, stores, catalogs |

### Request flow

```mermaid
flowchart LR
    C[Client / Swagger UI / Insomnia] -->|HTTP + Bearer JWT| SF[Spring Security filter chain]
    SF -->|401 / 403 ProblemDetail| C
    SF --> CT[Controller - web]
    CT -->|Bean Validation| SV[Service]
    SV --> PR[Pricing / policy - common.pricing]
    SV --> RP[Spring Data JPA repositories]
    RP --> DB[(PostgreSQL 16)]
    SV -. publishEvent .-> EV((Domain events))
    EV -.-> LS[Listeners in other modules]
    LS --> RP
    CT -->|DTO or ProblemDetail via GlobalExceptionHandler| C
```

### Domain events

```mermaid
flowchart TD
    REG[AuthService.register] -- UserRegisteredEvent --> W1[Wallet: create wallet and welcome bonus]
    PLACE[CheckoutService.placeOrder] -- OrderPlacedEvent --> CART[Cart: clear cart]
    PLACE -- OrderPlacedEvent --> COUP[Coupon: record redemption]
    PLACE -- OrderPlacedEvent --> W2[Wallet: debit redeemed gift points]
    PAY[PaymentService.complete - SUCCESS] -- PaymentSucceededEvent --> ORD[Order: PENDING_PAYMENT to CONFIRMED]
    ORD -- OrderStatusChangedEvent --> SHIP[Shipping: create / update shipment]
    ORD -- OrderStatusChangedEvent --> REF[Payment: refund on cancel]
    ORD -- OrderStatusChangedEvent --> W3[Wallet: award or reverse gift points]
    STAT[OrderStatusService] -- OrderStatusChangedEvent --> SHIP
```

(The event types live in `common/events`; the listeners are in each module's `listener` package.)

### Security model

- Stateless; no sessions. `POST /auth/login` and `POST /auth/register` return a self-issued **HS256 JWT** (`Authorization: Bearer <token>`), default lifetime 60 minutes.
- Public (no token): Swagger UI, `/v3/api-docs`, `/actuator/health`, `/actuator/info`, register, login, `POST /shipping/quote`, and `GET` on categories, books, sections, authors, publishers, `/store/policy`, `/coupons`, `/shipping/estimate`.
- `/api/v1/admin/**` requires role `ADMIN`; everything else requires a valid token.
- Logout revokes the token (checked on every request).
- Errors are RFC 7807 `ProblemDetail` with a machine-readable `code` property.

---

## Tech stack

Only what the project actually uses.

| Area | Technology |
|---|---|
| Language / runtime | Java 17 |
| Framework | Spring Boot 4.0.10 (Spring MVC, Spring Data JPA/Hibernate, Bean Validation, Actuator) |
| Security | Spring Security + OAuth2 resource server, Nimbus JOSE (self-issued HMAC JWT), BCrypt |
| Database | PostgreSQL 16 (runtime); H2 in PostgreSQL mode (tests only) |
| Schema management | `schema.sql` + `data.sql` run at startup (`spring.sql.init.mode=always`, idempotent); `ddl-auto=none`. No Flyway/Liquibase |
| API docs | springdoc-openapi 3.0.3 (Swagger UI) |
| Build | Maven (wrapper `./mvnw`) |
| Tests | JUnit 5, Spring Boot test slices, MockMvc, Spring Security Test |

---

## Features by customer journey

| Journey | What the API provides | Main endpoints (under `/api/v1`) |
|---|---|---|
| Register / login | Register (welcome bonus), login, logout, profile | `POST /auth/register`, `POST /auth/login`, `POST /auth/logout`, `GET/PUT /auth/me` |
| Catalog by category | Category tree, books by category with search, filters (language, format, price, rating, stock) and sorting | `GET /categories`, `GET /categories/{slug}`, `GET /books?category=...` |
| Publishers and authors as brands | Browse brands and their books; follow writers | `GET /publishers`, `/publishers/{id}/books`, `GET /authors`, `/authors/{id}/books`, `PUT/DELETE /me/writers/{authorId}` |
| Product detail | Details, ratings and reviews, **tentative delivery date**, **related books** | `GET /books/{id}`, `GET /books/{id}/related`, `GET /books/{id}/reviews` |
| Cart | Add, update quantity, remove, clear, count; price summary | `GET /cart`, `POST /cart/items`, `PUT/DELETE /cart/items/{bookId}`, `GET /cart/count` |
| Address | Address book with default address, Indian PIN/phone validation | `GET/POST /addresses`, `PUT/DELETE /addresses/{id}`, `PUT /addresses/{id}/default` |
| Coupons | List active coupons, validate a code | `GET /coupons`, `POST /coupons/validate` |
| Gift points | Earn on purchase, redeem at checkout (`redeemPoints`), ledger | `POST /checkout/preview`, `GET /wallet/points/transactions` |
| Checkout and order | Price preview (coupon, points, tax, delivery), place order | `POST /checkout/preview`, `POST /orders` |
| Payments | Credit card, debit card, UPI, wallet (simulated) | `POST /payments`, `POST /payments/{id}/complete`, `POST /wallet/top-up` |
| Confirmation | Purchase confirmation with payment and delivery details | `GET /orders/{id}/confirmation` |
| Cancel within 48 h | Customer cancel (policy window) with automatic refund | `POST /orders/{id}/cancel` (also `POST /orders/{id}/return`) |
| Order history and buy again | Paged history, detail, shipments/tracking, re-add items to cart | `GET /orders`, `GET /orders/{id}`, `GET /orders/{id}/shipments`, `POST /orders/{id}/buy-again` |
| Recommendations | Home sections: recommended, bestsellers, new launches; wishlist | `GET /sections/recommended`, `/sections/bestsellers`, `/sections/new-launches`, `GET/POST /wishlist` |
| Admin | CRUD for books, authors, publishers, categories, coupons, stores/policies/catalogs; order status; stock | `/admin/**` |

Full list of operations: [`docs/openapi.yaml`](docs/openapi.yaml) or Swagger UI.

---

## Prerequisites

- JDK 17 (the Maven wrapper downloads Maven itself)
- Docker **or** a native PostgreSQL 16 installation
- `curl` (optional, for smoke testing); [Insomnia](https://insomnia.rest/) (optional, for the API collection)

---

## Database setup

The application expects PostgreSQL on **port 5434**, database/user/password `bookworm` by default.

### Option A - Docker (recommended)

```bash
docker run -d --name bookworm-postgres \
  -e POSTGRES_DB=bookworm \
  -e POSTGRES_USER=bookworm \
  -e POSTGRES_PASSWORD=bookworm \
  -p 5434:5432 \
  postgres:16-alpine
```

Later: `docker stop bookworm-postgres` / `docker start bookworm-postgres`. The schema and seed data are applied by the application on startup, so no manual SQL is required.

### Option B - Native PostgreSQL

1. Install PostgreSQL 16 and start it.
2. Create the role and database:

   ```sql
   CREATE ROLE bookworm WITH LOGIN PASSWORD 'bookworm';
   CREATE DATABASE bookworm OWNER bookworm;
   ```
3. Point the app at it with environment variables (no file edits needed):

   ```bash
   export DB_URL=jdbc:postgresql://localhost:5432/bookworm   # your host/port
   export DB_USERNAME=bookworm
   export DB_PASSWORD=bookworm
   ```
   or edit `spring.datasource.*` in `bookstore-api/src/main/resources/application.properties`.

### Configuration reference

From `application.properties`:

| Environment variable | Property | Default |
|---|---|---|
| `DB_URL` | `spring.datasource.url` | `jdbc:postgresql://localhost:5434/bookworm` |
| `DB_USERNAME` | `spring.datasource.username` | `bookworm` |
| `DB_PASSWORD` | `spring.datasource.password` | `bookworm` |
| `SERVER_PORT` | `server.port` | `8080` |
| `BOOKWORM_JWT_SECRET` | `bookworm.security.jwt.secret` | dev-only value (must be at least 32 bytes) |
| - | `bookworm.security.jwt.expiry-minutes` | `60` |
| - | `bookworm.cors.allowed-origins` | `http://localhost:3000,http://localhost:5173` |
| - | `bookworm.timezone` | `Asia/Kolkata` |

Set `BOOKWORM_JWT_SECRET` to a strong value anywhere outside local development. More in [`docs/06-deployment.md`](docs/06-deployment.md).

---

## Build and run

```bash
cd bookstore-api
./mvnw clean install        # compiles, runs the test suite (H2, no Postgres needed), packages the jar
./mvnw spring-boot:run      # starts on http://localhost:8080 (PostgreSQL must be up)
```

Then open:

- Swagger UI: <http://localhost:8080/swagger-ui.html> (use **Authorize** and paste the `accessToken` from login)
- Health: <http://localhost:8080/actuator/health>

Quick check:

```bash
curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"reader@bookworm.in","password":"Reader@123"}'
```

An importable Insomnia collection is in [`docs/api-collection/bookworm-insomnia.json`](docs/api-collection/bookworm-insomnia.json) (Insomnia: *Import* -> select the file; set the `token` environment variable from the login response).

---

## Seed accounts and sample data

Loaded from `data.sql` on every start (idempotent). These are **development-only** credentials.

| Role | Email | Password | Notes |
|---|---|---|---|
| ADMIN | `admin@bookworm.in` | `Admin@123` | Empty wallet |
| CUSTOMER | `reader@bookworm.in` | `Reader@123` | Wallet Rs 2000.00, 200 gift points, at least one historical order |

Seed data also contains two stores (`BW-ONLINE` default, `BW-CAMPUS`), catalogs (`main-catalogue` public, `members-exclusives` members-only), categories, authors, publishers, books and these coupons:

| Code | Rule |
|---|---|
| `WELCOME100` | Flat Rs 100 off, min order Rs 499, once per customer |
| `READ10` | 10% off up to Rs 150, min order Rs 299 |
| `BOOKWORM20` | 20% off up to Rs 300, min order Rs 999, usage limit 500, 2 per customer |
| `EXPIRED50` | Expired (for negative tests) |

---

## Simulated payments

No real payment provider is called (`SimulatedPaymentGateway`). Flow: `POST /payments` (order id + method) creates an `INITIATED` payment; `POST /payments/{id}/complete` supplies the instrument and returns `SUCCESS` or `FAILED`. On success the order becomes `CONFIRMED`.

| Method | Success | Declined |
|---|---|---|
| `CREDIT_CARD` / `DEBIT_CARD` | Any valid card, e.g. `4111111111111111`, expiry `MM/YYYY`, 3-digit CVV | Card number ending in `0002`, e.g. `4000000000000002` ("Card declined by issuer") |
| `UPI` | Any valid id, e.g. `reader@okaxis` | UPI id starting with `fail`, e.g. `fail@upi` ("UPI request declined") |
| `WALLET` | Wallet balance covers the total (no body fields needed) | Insufficient balance ("Insufficient wallet balance") |

Card request body example:

```json
{ "card": { "cardNumber": "4111111111111111", "nameOnCard": "Riya Sharma", "expiry": "12/2030", "cvv": "123" } }
```

A failed payment can be retried by initiating a new payment. Completing a payment twice returns `409 PAYMENT_ALREADY_COMPLETED`.

---

## Business rules summary

Defaults come from the store policy (`GET /store/policy`, editable by admin per store). Full list with ids (BR-xxx) in [`docs/01-requirements-analysis.md`](docs/01-requirements-analysis.md) section 6.

| Area | Rule |
|---|---|
| Pricing | `subtotal` = sum of unit price x quantity; `coupon discount` (one per order) is subtracted; gift points discount is subtracted; `taxable` = subtotal - coupon - points |
| Coupons | `FLAT` or `PERCENT` (rounded half-up, capped by `max_discount`); must be active, in its validity window, meet the minimum order, and be within total and per-user limits |
| Gift points | 1 point = Rs 1; welcome bonus 50 points; earn 1 point per Rs 100 of order total when the order is confirmed; redeem at most 20% of (subtotal - coupon) and not more than the balance |
| Tax | 5% GST on the taxable amount (rounded half-up to 2 dp); delivery is not taxed |
| Delivery charge | Rs 0 for eBook-only orders; Rs 0 if subtotal is at least Rs 499; otherwise by zone: local Rs 30, regional Rs 50, national Rs 80 |
| Delivery zone and date | Compared with warehouse PIN `560001`: same first 3 digits = local (+0 days), same first digit = regional (+1), else national (+2). Date = today (Asia/Kolkata) + max delivery days of the items + zone days; Sundays move to Monday; eBooks are immediate |
| Total | `taxable + tax + delivery` |
| Cart | 1 to 10 per line (eBooks max 1), limited by stock |
| Orders | `PENDING_PAYMENT -> CONFIRMED -> SHIPPED -> DELIVERED -> RETURN_REQUESTED -> RETURNED`; cancel from `PENDING_PAYMENT`/`CONFIRMED` |
| Cancellation | Customer can cancel within **48 hours** of placing the order (policy `cancellationWindowHours`); admin can cancel any time before shipping |
| Returns | Within 7 days of delivery |
| Refunds | Full amount; wallet payments go back to the wallet, card/UPI to the original method (simulated); redeemed points restored, earned points reversed |
| Reviews | One per user per book, rating 1-5, comment up to 100 chars |

---

## Testing

```bash
cd bookstore-api
./mvnw clean verify         # unit + integration tests, in-memory H2 (PostgreSQL mode), no Docker needed
```

- Tests use the `test` profile with `src/test/resources/application-test.properties` (H2 `jdbc:h2:mem:bookworm`), running the same `schema.sql` and `data.sql`.
- Coverage: pricing/coupon/delivery/rating unit tests, service tests, MockMvc controller tests for every module, a security matrix test and JWT tests, plus seed-data checks. Test strategy: [`docs/04-test-plan.md`](docs/04-test-plan.md).
- **Smoke test against a real PostgreSQL instance:** `bookstore-api/scripts/smoke-test.sh` — 29 curl/jq API steps (GET/POST/PUT/PATCH/DELETE) across the full purchase journey, then 15 database checks via psql. Start the database and the app first.
- **Spec conformance:** `python3 bookstore-api/scripts/check-spec-conformance.py` diffs the running app's `/v3/api-docs` against `docs/openapi.yaml` (99/99 operations match).
- **Test report:** [`docs/05-test-report.md`](docs/05-test-report.md) — 316 tests (92 unit, 209 module integration, 15 journey), FR coverage and defects found/fixed.

---

## Project structure

```
FDE-Backend_Project/
├── README.md
├── bookstore-api/                      Spring Boot application
│   ├── pom.xml
│   ├── mvnw, mvnw.cmd, .mvn/           Maven wrapper
│   └── src/
│       ├── main/
│       │   ├── java/com/bookworm/bookstore/
│       │   │   ├── BookstoreApiApplication.java
│       │   │   ├── config/             clock, properties, OpenAPI, CORS
│       │   │   ├── security/           SecurityConfig, JwtService, handlers
│       │   │   ├── common/             pricing, exceptions, events, dto, mapper, util
│       │   │   ├── user/               auth, profile, addresses
│       │   │   ├── catalog/            categories, books, authors, publishers, sections
│       │   │   ├── review/  wishlist/  reviews, wishlist, followed writers
│       │   │   ├── cart/  coupon/      cart, buy-again, coupons
│       │   │   ├── order/              checkout, orders, lifecycle
│       │   │   ├── payment/  wallet/   gateway, payments, refunds, wallet, gift points
│       │   │   ├── shipping/  store/   shipping quote, shipments, store policy
│       │   │   └── admin/              catalog and store administration
│       │   └── resources/
│       │       ├── application.properties
│       │       ├── schema.sql
│       │       └── data.sql
│       └── test/
│           ├── java/com/bookworm/bookstore/   unit, controller and integration tests
│           └── resources/application-test.properties
└── docs/
    ├── 01-requirements-analysis.md
    ├── 02-data-model.md
    ├── 03-implementation-plan.md
    ├── 04-test-plan.md
    ├── 06-deployment.md
    ├── PULL_REQUEST.md
    ├── openapi.yaml
    ├── api-collection/bookworm-insomnia.json
    └── sql/{schema.sql,data.sql}       design copies of the DB scripts
```

---

## SDLC and AI-assisted workflow

The project followed a document-first, contract-first process, with AI agents doing the analysis, design and coding under human direction and review.

1. **Requirements analysis** - from the capstone brief and customer-journey screens to functional requirements, roles, business rules and error codes ([`01`](docs/01-requirements-analysis.md)).
2. **Data model** - ER design, `schema.sql` and idempotent `data.sql` seed ([`02`](docs/02-data-model.md), [`docs/sql/`](docs/sql)).
3. **OpenAPI specification** - the API contract written before any code ([`openapi.yaml`](docs/openapi.yaml)); it wins over prose docs on field names and status codes.
4. **Implementation plan** - baseline, package layout, layering conventions, file-ownership rules and the event catalogue ([`03`](docs/03-implementation-plan.md)).
5. **Parallel implementation by work packages** - a foundation package (WP0: config, security, entities, repositories, common code) first, then feature packages (identity, catalog, store/admin, reviews and wishlist, cart and coupons, orders, payments and wallet, shipping) developed concurrently by separate agents. Isolation came from strict file ownership and cross-module communication only via domain events.
6. **Testing** - unit, slice and integration tests per module on H2, plus the smoke script against PostgreSQL ([`04`](docs/04-test-plan.md)).
7. **QA** - the running app's `/v3/api-docs` compared with `openapi.yaml`, end-to-end journey runs, and database checks.
8. **Pull request** - `feature/api-implementation` -> `main` with summary, endpoint list and test evidence ([`docs/PULL_REQUEST.md`](docs/PULL_REQUEST.md)).

---

## Documentation index

| Document | Purpose |
|---|---|
| [`docs/01-requirements-analysis.md`](docs/01-requirements-analysis.md) | Requirements, roles, business rules, error codes |
| [`docs/02-data-model.md`](docs/02-data-model.md) | ER model and table design |
| [`docs/03-implementation-plan.md`](docs/03-implementation-plan.md) | Architecture, conventions, work packages |
| [`docs/04-test-plan.md`](docs/04-test-plan.md) | Test strategy and smoke script spec |
| [`docs/openapi.yaml`](docs/openapi.yaml) | OpenAPI 3 contract |
| [`docs/06-deployment.md`](docs/06-deployment.md) | Local deployment, configuration, health checks, optional OpenShift guidance |
| [`docs/api-collection/bookworm-insomnia.json`](docs/api-collection/bookworm-insomnia.json) | Insomnia collection |
| [`docs/PULL_REQUEST.md`](docs/PULL_REQUEST.md) | Pull request description |
