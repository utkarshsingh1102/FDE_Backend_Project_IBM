# 03 — Implementation Plan

Contract documents: `01-requirements-analysis.md` (FR/BR ids), `02-data-model.md` + `sql/schema.sql` + `sql/data.sql`, `openapi.yaml` (paths, DTO field names, status codes), `04-test-plan.md`. **If this plan and `openapi.yaml` disagree on a field name or status code, `openapi.yaml` wins.** Implementation agents do not change contracts; they report gaps to the lead.

---

## 1. Technical baseline

| Item | Decision |
|---|---|
| Runtime | Java 17, Spring Boot 4.0.10 (Spring Framework 7, Spring Security 7, Hibernate 7, Jackson 3), Maven wrapper `./mvnw` |
| Module root | `bookstore-api/`, base package `com.bookworm.bookstore` |
| DB | PostgreSQL 16 at `jdbc:postgresql://localhost:5434/bookworm` (user/password `bookworm`); tests: H2 in-memory, PostgreSQL mode |
| Schema | `spring.sql.init` with `schema.sql` + `data.sql` (`mode=always`, idempotent). `spring.jpa.hibernate.ddl-auto=none`. No Flyway/Liquibase. |
| Auth | `spring-boot-starter-security-oauth2-resource-server`; self-issued HS256 JWT via `NimbusJwtEncoder`/`NimbusJwtDecoder` (Nimbus is already transitive) |
| API docs | `org.springdoc:springdoc-openapi-starter-webmvc-ui` **3.0.x** (the Boot-4 line; use the latest 3.0.x available on Maven Central) → `/swagger-ui.html`, `/v3/api-docs` |
| Forbidden | Lombok, MapStruct, Flyway, Liquibase, Redis, Kafka, any third-party JWT lib, any real payment SDK, Testcontainers (Docker not required for tests) |

### 1.1 `pom.xml` changes (WP0 only)

1. Add `springdoc-openapi-starter-webmvc-ui` (3.0.x; as built: **3.0.3**, property `springdoc.version`).
2. Change H2 `<scope>runtime</scope>` → `<scope>test</scope>`.
3. Keep every other generated starter. Do not add other dependencies.
4. Overridable build output directory (parallel builds in one working tree): property
   `<buildDir>${project.basedir}/target</buildDir>` and `<build><directory>${buildDir}</directory>`.
   Example: `./mvnw -q -DbuildDir=target-wp2 test` (`target-*/` is git-ignored).

### 1.2 Configuration (WP0)

`src/main/resources/application.properties`:

```properties
spring.application.name=bookstore-api
server.port=${SERVER_PORT:8080}

spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5434/bookworm}
spring.datasource.username=${DB_USERNAME:bookworm}
spring.datasource.password=${DB_PASSWORD:bookworm}

spring.sql.init.mode=always
spring.sql.init.schema-locations=classpath:schema.sql
spring.sql.init.data-locations=classpath:data.sql
spring.jpa.hibernate.ddl-auto=none
spring.jpa.open-in-view=false
spring.jpa.properties.hibernate.jdbc.time_zone=UTC

spring.mvc.problemdetails.enabled=true
spring.jackson.default-property-inclusion=always

management.endpoints.web.exposure.include=health,info

springdoc.api-docs.path=/v3/api-docs
springdoc.swagger-ui.path=/swagger-ui.html
springdoc.paths-to-match=/api/v1/**

bookworm.timezone=Asia/Kolkata
bookworm.security.jwt.issuer=bookworm-api
bookworm.security.jwt.expiry-minutes=60
bookworm.security.jwt.secret=${BOOKWORM_JWT_SECRET:dev-only-change-me-bookworm-jwt-secret-0123456789abcdef}
bookworm.cors.allowed-origins=http://localhost:3000,http://localhost:5173
```

`src/test/resources/application-test.properties`:

```properties
spring.datasource.url=jdbc:h2:mem:bookworm;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1
spring.datasource.username=sa
spring.datasource.password=
spring.datasource.driver-class-name=org.h2.Driver
spring.sql.init.mode=always
spring.jpa.hibernate.ddl-auto=none
logging.level.org.springframework.security=WARN
```

The generated `BookstoreApiApplicationTests` must be annotated `@ActiveProfiles("test")` (WP0) so `./mvnw verify` never needs PostgreSQL.

---

## 2. Package layout

```
com.bookworm.bookstore
├── BookstoreApiApplication.java
├── config/                      WP0  ClockConfig, OpenApiConfig, WebConfig(CORS), BookwormProperties
├── security/                    WP0  SecurityConfig, JwtService, IssuedToken, JwtProperties, RevokedTokenValidator,
│                                     RolesClaimConverter, CurrentUser, ProblemAuthenticationEntryPoint,
│                                     ProblemAccessDeniedHandler
├── common/                      WP0
│   ├── domain/                  AuditableEntity (@MappedSuperclass createdAt/updatedAt)
│   ├── exception/               ApiException, NotFoundException, ConflictException, BusinessRuleException,
│   │                            RequestValidationException, UnauthorizedException, ErrorCode, ProblemDetailFactory,
│   │                            GlobalExceptionHandler
│   ├── web/                     PageResponse<T>, PageRequests
│   ├── events/                  UserRegisteredEvent, OrderPlacedEvent, PaymentSucceededEvent,
│   │                            OrderStatusChangedEvent
│   ├── pricing/                 PolicyProvider, StorePolicySnapshot, PricingCalculator, PricingLine,
│   │                            PriceBreakdown, CouponEvaluator, CouponEvaluation, DeliveryEstimator
│   ├── access/                  BookAccessGuard (entitlement / visibility)
│   ├── dto/                     BookSummaryResponse, BookDetailResponse, AuthorRef, CategoryRef,
│   │                            PublisherRef, PriceSummaryResponse, FieldErrorResponse
│   ├── mapper/                  BookMapper (Book → summary/detail)
│   └── util/                    SlugUtil, ReferenceGenerator, MaskingUtil, MoneyUtil
├── user/        domain+repository: WP0 │ web, service, dto: WP1
├── store/       domain+repository: WP0 │ web, service, dto: WP3
├── catalog/     domain+repository: WP0 │ web, service, dto: WP2
├── admin/                               │ catalog/, store/ (web, service, dto): WP3
├── review/      domain+repository: WP0 │ web, service, dto: WP4
├── wishlist/    domain+repository: WP0 │ web, service, dto: WP4   (wishlist + followed writers)
├── cart/        domain+repository: WP0 │ web, service, dto, listener: WP5
├── coupon/      domain+repository: WP0 │ web, service, dto, listener: WP5
├── order/       domain+repository: WP0 │ web, service, dto, listener: WP6
├── payment/     domain+repository: WP0 │ web, service, dto, listener: WP7
├── wallet/      domain+repository: WP0 │ web, service, dto, listener: WP7
└── shipping/    domain+repository: WP0 │ web, service, dto, listener: WP8
```

Each feature package uses exactly these sub-packages: `domain` (entities, enums), `repository` (Spring Data interfaces), `service`, `web` (controllers), `dto` (records), `listener` (event listeners).

---

## 3. Layering and conventions (all WPs)

1. **Controller → Service → Repository.** Controllers are thin: map path/body → service call → DTO; no repository access, no business rules. All controllers are under `@RequestMapping("/api/v1/...")`.
2. **DTOs are Java records** in `<feature>.dto`, named `XxxRequest` / `XxxResponse`; JSON field names exactly as in `openapi.yaml`. Entities are never serialised. Mapping is hand-written (static `from(Entity)` factory on the response record or a small `XxxMapper` class in the feature's `service` package).
3. **Validation**: `@Valid @RequestBody`; Jakarta constraints on record components (`@NotBlank`, `@Size`, `@Pattern`, `@Min`, `@Max`, `@Email`, `@Positive`, `@DecimalMin`). Controllers annotated `@Validated` when validating `@RequestParam`/`@PathVariable`. Cross-field rules (e.g. card expiry in the past, Luhn) throw `RequestValidationException(List<FieldErrorResponse>)` → 400.
4. **Errors**: throw `NotFoundException` (404, `NOT_FOUND`), `ConflictException(code, msg)` (409), `BusinessRuleException(code, msg)` (422), `RequestValidationException` (400). Codes are constants in `ErrorCode` (WP0 defines **all** codes from 01 §7). Never return error bodies manually. `GlobalExceptionHandler` (extends `ResponseEntityExceptionHandler`) produces `ProblemDetail` with `type = https://bookworm.example.com/problems/<code-lower-kebab>`, `title` = HTTP reason phrase, `detail`, `instance` = request URI, properties `code`, `timestamp`, and `errors` (validation only). It also maps: `MethodArgumentNotValidException`/`HandlerMethodValidationException`/`ConstraintViolationException` → 400 `VALIDATION_FAILED`; `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException` → 400 `MALFORMED_REQUEST`; `ObjectOptimisticLockingFailureException` → 409 `CONCURRENT_MODIFICATION`; `DataIntegrityViolationException` → 409 `RESOURCE_IN_USE`; `AccessDeniedException` → 403 `FORBIDDEN`; `NoResourceFoundException` → 404; anything else → 500 `INTERNAL_ERROR` (logged with stack trace, body without it). Security filter errors use `ProblemAuthenticationEntryPoint` (401 `UNAUTHORIZED`; `TOKEN_REVOKED` when the JWT validator reported revocation) and `ProblemAccessDeniedHandler` (403).
5. **Ownership/visibility**: resources of another user → `NotFoundException` (404), never 403. Use repository methods `findByIdAndUserId`.
6. **Current user**: inject `CurrentUser` (WP0) and call `requireUserId()`, `userId()` (Optional, for optional-auth endpoints), `isAdmin()`. JWT `sub` = user id.
7. **Transactions**: `@Transactional` on service methods that write; `@Transactional(readOnly = true)` on read services. Never on controllers. `spring.jpa.open-in-view=false` ⇒ build DTOs inside the transaction (fetch joins / `@EntityGraph` for lazy associations).
8. **Time**: inject `java.time.Clock` (WP0 bean, zone Asia/Kolkata). `Instant.now(clock)`, `LocalDate.now(clock)`. Never call `now()` without the clock in services.
9. **Money**: `BigDecimal`, `setScale(2, RoundingMode.HALF_UP)` via `MoneyUtil.scale()`. Never `double`.
10. **Pagination**: accept `page`, `size` request params, build with `PageRequests.of(page, size, sort)` (clamps size to 1..100), return `PageResponse.from(page, mapper)`.
11. **Enums** in JSON are the enum constant names. Request enums are bound by Jackson/Spring (`BookFormat`, etc.); sort keys (`price_asc`) are parsed by the owning service (unknown → 400 `MALFORMED_REQUEST`).
12. **HTTP semantics**: POST create → 201 + `Location` header (`ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")`); DELETE → 204; idempotent PUT follow/unfollow → 204.
13. **Logging**: SLF4J; INFO on state changes (`order placed id=… number=…`, `payment id=… status=…`, `order id=… CONFIRMED→SHIPPED`); never log passwords, tokens, card numbers, CVV.
14. **Constructor injection only**; classes `final`-field style; no field `@Autowired`.
15. **Naming**: services `XxxService` (concrete classes, no interface needed), controllers `XxxController`, listeners `XxxEventListener`.

---

## 4. Ownership rules (the parallel-safety contract)

1. **File ownership**: each WP creates/edits only the files listed for it. After WP0 merges, these WP0 files are **frozen** (change only via the lead): `pom.xml`, `application*.properties`, `schema.sql`, `data.sql`, everything in `config/`, `security/`, `common/`, all `*/domain/*` entities and `*/repository/*` interfaces, test support in `src/test/java/com/bookworm/bookstore/support/`.
2. **Need a new query?** Do *not* edit a WP0 repository. Create a query class in your own package, e.g. `catalog.service.BookSearchQuery` (`@Repository` + `EntityManager` JPQL/Criteria). Exception: a WP may add derived query methods to repositories **inside its own feature package** only if it is the table's write-owner (table below) — prefer the query-class route anyway.
3. **Table write-ownership** (any WP may *read* any table):

| Tables | Write owner |
|---|---|
| users, revoked_tokens, addresses | WP1 |
| stores, store_policies, catalogs, categories, authors, publishers, books (master data), book_categories | WP3 |
| reviews, wishlist_items, author_follows, books.rating_* (via `BookRepository.updateRating`) | WP4 |
| carts, cart_items, coupons, coupon_redemptions | WP5 |
| orders, order_items, order_status_history, books.stock_quantity / copies_sold (via WP0 counter methods) | WP6 |
| payments, refunds, wallets, wallet_transactions, gift_point_transactions | WP7 |
| shipments | WP8 |

4. **Cross-module side effects only via events** (§5). No WP imports another feature WP's `service`/`web`/`listener` classes — only WP0 code (`common`, `security`, `config`, `*.domain`, `*.repository`). This guarantees every WP compiles and tests against WP0 alone.

---

## 5. Domain events (WP0 defines, feature WPs publish/listen)

All in `common.events`, Java records, published with `ApplicationEventPublisher`, consumed with **`@EventListener` (synchronous, same transaction)** — *not* `@TransactionalEventListener` — so a listener exception rolls back the whole use case.

| Event | Fields | Publisher | Listeners |
|---|---|---|---|
| `UserRegisteredEvent` | `Long userId` | WP1 `AuthService.register` | WP7 `WalletEventListener` → create wallet + welcome bonus |
| `OrderPlacedEvent` | `Long orderId, Long userId, Long couponId (nullable), BigDecimal couponDiscount, int pointsRedeemed` | WP6 `CheckoutService.placeOrder` | WP5 `CartEventListener` → clear cart; WP5 `CouponEventListener` → insert redemption, `used_count+1`; WP7 `WalletEventListener` → debit points (`REDEEM`), throws `BusinessRuleException(POINTS_INSUFFICIENT)` if balance too low |
| `PaymentSucceededEvent` | `Long paymentId, Long orderId, Long userId, BigDecimal amount` | WP7 `PaymentService.complete` | WP6 `OrderEventListener` → transition to CONFIRMED (which publishes `OrderStatusChangedEvent`) |
| `OrderStatusChangedEvent` | `Long orderId, Long userId, OrderStatus from, OrderStatus to, Instant at` | WP6 `OrderStatusService.transition` (the only place that changes `orders.status`) | WP5 coupon release on CANCELLED; WP7 points EARN on CONFIRMED, RESTORE/REVERSAL + refund on CANCELLED/RETURNED; WP8 shipment create/sync on CONFIRMED, SHIPPED, DELIVERED, CANCELLED, RETURN_REQUESTED, RETURNED |

Listeners load what they need via repositories (e.g. `OrderRepository.findById(orderId)`), must be idempotent where cheap (e.g. do not create a second FORWARD shipment), and must not catch-and-swallow exceptions.

---

## 6. Shared building blocks provided by WP0 (signatures are binding)

```java
// common.pricing
public record StorePolicySnapshot(Long storeId, int cancellationWindowHours, int returnWindowDays,
    BigDecimal freeDeliveryThreshold, BigDecimal taxRatePercent, BigDecimal localDeliveryCharge,
    BigDecimal regionalDeliveryCharge, BigDecimal nationalDeliveryCharge, String warehousePincode,
    int pointsEarnPer100, BigDecimal pointValue, int maxPointsRedeemPercent, int welcomeBonusPoints,
    int maxQtyPerItem) { static StorePolicySnapshot from(StorePolicy p) }

@Component public class PolicyProvider {
  StorePolicySnapshot current();          // policy of stores.is_default = true (IllegalStateException if none)
  Store defaultStore();
}

public record PricingLine(BigDecimal unitPrice, int quantity, BookFormat format, int deliveryDays) {}
public record PriceBreakdown(int itemCount, BigDecimal subtotal, String couponCode, BigDecimal couponDiscount,
    int pointsRedeemed, BigDecimal pointsDiscount, BigDecimal taxableAmount, BigDecimal taxRatePercent,
    BigDecimal taxAmount, BigDecimal deliveryCharge, boolean freeDeliveryApplied, BigDecimal amountToFreeDelivery,
    BigDecimal totalAmount, int pointsToEarn, int maxRedeemablePoints) {}

@Component public class PricingCalculator {
  /** BR-PRC-1..8. Throws BusinessRuleException POINTS_REDEEM_LIMIT_EXCEEDED / POINTS_INSUFFICIENT. */
  PriceBreakdown calculate(List<PricingLine> lines, String couponCode, BigDecimal couponDiscount,
                           int redeemPoints, int availablePoints, ShippingZone zone, StorePolicySnapshot policy);
  int maxRedeemablePoints(BigDecimal subtotal, BigDecimal couponDiscount, StorePolicySnapshot policy);
  BigDecimal deliveryCharge(BigDecimal subtotal, boolean allDigital, ShippingZone zone, StorePolicySnapshot policy);
  int pointsToEarn(BigDecimal totalAmount, StorePolicySnapshot policy);
}

public record CouponEvaluation(boolean valid, BigDecimal discount, String reasonCode, String message) {}
@Component public class CouponEvaluator {
  /** BR-PRC-2. Never throws for business reasons; reasonCode ∈ COUPON_INVALID (inactive/unknown),
   *  COUPON_EXPIRED (now outside validity), COUPON_MIN_ORDER_NOT_MET, COUPON_USAGE_EXCEEDED (total or per user). */
  CouponEvaluation evaluate(Coupon coupon /*nullable = unknown code*/, BigDecimal subtotal, long userRedemptions, Instant now);
  /** Same, but throws BusinessRuleException(reasonCode, message) when invalid; returns the discount. */
  BigDecimal requireDiscount(Coupon coupon, BigDecimal subtotal, long userRedemptions, Instant now);
}

@Component public class DeliveryEstimator {          // BR-SHP-1, BR-SHP-2
  ShippingZone resolveZone(String pincode, String warehousePincode, boolean allDigital); // null pincode → REGIONAL
  int extraDays(ShippingZone zone);                    // LOCAL 0, REGIONAL 1, NATIONAL 2, DIGITAL 0
  LocalDate estimate(int maxDeliveryDays, ShippingZone zone);  // from LocalDate.now(clock); DIGITAL → today; Sunday → +1
  LocalDate estimateForBook(Book book);                // REGIONAL assumption; EBOOK → today
}

// common.access
@Component public class BookAccessGuard {
  boolean isVisible(Book book);          // active && catalog.active && (PUBLIC || authenticated) ; ADMIN sees all active
  Book requireVisibleBook(Long bookId);  // else NotFoundException
  Set<CatalogVisibility> visibleCatalogTypes(); // {PUBLIC} for guests, {PUBLIC, MEMBERS_ONLY} otherwise
}

// common.mapper
@Component public class BookMapper {
  BookSummaryResponse toSummary(Book book);  // uses DeliveryEstimator.estimateForBook, tags sorted by sortOrder
  BookDetailResponse toDetail(Book book);    // breadcrumb = [primaryCategory.parent, primaryCategory]
}

// common.util
SlugUtil.slugify("The Art of Focus") → "the-art-of-focus"
ReferenceGenerator: orderNumber(LocalDate) → "BW-yyyyMMdd-" + 6 [A-Z0-9]; transactionRef() → "TXN"+12; refundRef() → "RFD"+12;
                    trackingNumber() → "BWTRK"+10 digits   (SecureRandom)
MaskingUtil: maskCard("4111111111111111") → "XXXX-XXXX-XXXX-1111"; maskUpi("riya@okaxis") → "ri****@okaxis";
             cardNetwork(number) → VISA|MASTERCARD|RUPAY|AMEX|OTHER; luhnValid(number)
MoneyUtil.scale(BigDecimal) → setScale(2, HALF_UP)

// security
@Component public class JwtService { IssuedToken issue(User user); }   // record IssuedToken(String token, String jti, Instant expiresAt, long expiresInSeconds)
@Component public class CurrentUser { Long requireUserId(); Optional<Long> userId(); boolean isAdmin();
                                      Optional<String> tokenId(); Optional<Instant> tokenExpiry();
                                      boolean isAuthenticated(); Optional<Jwt> jwt(); }   // last two added as built

// common.exception (as built)
enum ErrorCode { ...all codes of 01 §7...; HttpStatus status(); String slug(); }
new NotFoundException(String msg) / NotFoundException.of("Book", id)   // "Book 7 not found"
new ConflictException(ErrorCode, String)        // 409
new BusinessRuleException(ErrorCode, String)    // 422 (HttpStatus.UNPROCESSABLE_CONTENT)
new RequestValidationException(List<FieldErrorResponse>) / RequestValidationException.of(field, msg)  // 400 VALIDATION_FAILED
new UnauthorizedException(ErrorCode, String)    // 401, e.g. INVALID_CREDENTIALS (added as built for WP1 login)
new ApiException(HttpStatus, ErrorCode, String) // base class, usable directly for any other status
```

`PriceBreakdown.maxRedeemablePoints` = `min(maxRedeemablePoints(subtotal, couponDiscount, policy), availablePoints)` (0 when `availablePoints` = 0, e.g. cart view). `calculate` checks `POINTS_REDEEM_LIMIT_EXCEEDED` before `POINTS_INSUFFICIENT`; `couponDiscount` is capped at the subtotal; a null zone means REGIONAL.

`PriceSummaryResponse.from(PriceBreakdown)` (common.dto) is the single JSON shape for `PriceSummary` used by cart, checkout preview and orders (orders build a `PriceBreakdown` from their stored snapshot columns).

**Security matrix (`SecurityConfig`, WP0, complete up front):**

```java
http.csrf(c -> c.disable()).cors(Customizer.withDefaults())
    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
    .authorizeHttpRequests(a -> a
        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", "/actuator/health", "/actuator/info", "/error").permitAll()
        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/shipping/quote").permitAll()
        .requestMatchers(HttpMethod.GET, "/api/v1/categories/**", "/api/v1/books/**", "/api/v1/sections/**",
            "/api/v1/authors/**", "/api/v1/publishers/**", "/api/v1/store/policy", "/api/v1/coupons",
            "/api/v1/shipping/estimate").permitAll()
        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
        .anyRequest().authenticated())
    .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(rolesConverter))
        .authenticationEntryPoint(problemEntryPoint))
    .exceptionHandling(e -> e.authenticationEntryPoint(problemEntryPoint).accessDeniedHandler(problemDeniedHandler));
```

JWT: `SecretKeySpec(secret.getBytes(UTF_8), "HmacSHA256")` (fail fast at startup if < 32 bytes); encoder `new NimbusJwtEncoder(new ImmutableSecret<>(key))` with `JwsHeader.with(MacAlgorithm.HS256)`; claims `iss`, `sub` (user id), `email`, `roles` (`["CUSTOMER"]`), `jti` (UUID), `iat`, `exp`. Decoder `NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build()` with validators `JwtTimestampValidator(Duration.ZERO)` whose clock is set to the application `Clock` bean (as built, instead of `JwtValidators.createDefaultWithIssuer`, so `MutableClock` controls expiry and a token is rejected exactly after 60 min) + `JwtIssuerValidator(issuer)` + `RevokedTokenValidator` (`RevokedTokenRepository.existsById(jti)` → failure `invalid_token`, description `Token revoked`). Authorities converter: `roles` claim → `ROLE_<role>`. `PasswordEncoder` bean = `BCryptPasswordEncoder(10)`.

As built, the permit-all list also contains `/v3/api-docs` and `/actuator/health/**`. Note: a token sent to a public endpoint is still validated; an expired/revoked token there yields 401 (clients must drop stale tokens). Document this in README.

---

## 7. Work packages

Execution waves:

```
Wave 1 (sequential):  WP0 Foundation  ── merged to feature/api-implementation, tag "wp0-done"
Wave 2 (parallel):    WP1  WP2  WP3  WP4  WP5  WP6  WP7  WP8     (each in its own git worktree/branch off wp0-done)
Wave 3 (sequential):  WP-Test  →  WP-QA/Docs
```

Each Wave-2 agent: branch `wp/<n>-<name>` from `wp0-done`, only touch owned files, run `./mvnw -q verify` in its own worktree (no shared `target/`), commit, hand back. When several agents share one working tree instead, each uses its own build directory: `./mvnw -q -DbuildDir=target-wp<N> verify`. The lead merges all into `feature/api-implementation` (no conflicts by construction) and runs the full build.

Every WP's "Definition of Done": compiles against WP0 only; owned endpoints match `openapi.yaml` (paths, methods, status codes, JSON field names); unit tests for each business rule listed; at least one `@IntegrationTest` (MockMvc, H2) per endpoint covering happy path + main error; `./mvnw verify` green; no edits outside owned files.

---

### WP0 — Foundation (single agent, first)

**Owns:** `pom.xml`; `src/main/resources/{application.properties, schema.sql, data.sql}`; `src/test/resources/application-test.properties`; `config/**`, `security/**`, `common/**`; every `*/domain/**` and `*/repository/**` listed below; `src/test/java/com/bookworm/bookstore/support/**`; the generated `BookstoreApiApplicationTests` (add `@ActiveProfiles("test")`).

**Tasks**

1. pom changes (§1.1); properties (§1.2); copy `docs/sql/schema.sql` and `docs/sql/data.sql` verbatim to `src/main/resources/`.
2. `config`: `ClockConfig` (`Clock.system(ZoneId.of(props.timezone()))`), `BookwormProperties` (`@ConfigurationProperties("bookworm")` record with nested `security.jwt{secret, issuer, expiryMinutes}`, `cors.allowedOrigins`, `timezone`; enable with `@ConfigurationPropertiesScan` on the application class or `@EnableConfigurationProperties`), `WebConfig` (CORS from properties for `/api/**`), `OpenApiConfig` (`OpenAPI` bean: title "Book Worm e-Bookstore API", version 1.0.0, `bearerAuth` http bearer JWT scheme as a global requirement).
3. `security`: everything in §6 (SecurityConfig, JwtService, RevokedTokenValidator, roles converter, CurrentUser, problem entry point & access-denied handler).
4. `common`: exceptions + `ErrorCode` (all codes of 01 §7) + `ProblemDetailFactory` + `GlobalExceptionHandler`; `PageResponse`/`PageRequests`; events; pricing; access; dto; mapper; util (§6).
5. **All entities** exactly per `02-data-model.md` (+ `AuditableEntity`), enums: `Role`, `CatalogVisibility`, `BookFormat`, `DiscountType`, `OrderStatus` (with `canTransitionTo`, `isPaid`), `ShippingZone`, `PaymentMethod`, `PaymentStatus`, `RefundDestination`, `RefundStatus`, `WalletTxnType`, `PointTxnType`, `ShipmentType`, `ShipmentStatus`. `ShippingAddress` `@Embeddable` with `@AttributeOverride`s to `ship_*` columns. `Book.categories` `@ManyToMany(fetch = LAZY) @JoinTable(name="book_categories")` `Set<Category>`. Every `ManyToOne` is `LAZY`.
6. **Repositories** (Spring Data JPA) with at least these methods:

| Repository | Methods |
|---|---|
| `UserRepository` | `Optional<User> findByEmailIgnoreCase(String)`, `boolean existsByEmailIgnoreCase(String)` |
| `RevokedTokenRepository` | `JpaRepository<RevokedToken, String>` |
| `AddressRepository` | `List<Address> findByUserIdOrderByIsDefaultDescCreatedAtDesc(Long)`, `Optional<Address> findByIdAndUserId(Long, Long)`, `long countByUserId(Long)`, `Optional<Address> findFirstByUserIdOrderByCreatedAtDesc(Long)`, `List<Address> findByUserIdAndIsDefaultTrue(Long)` |
| `StoreRepository` | `Optional<Store> findByIsDefaultTrue()`, `boolean existsByCode(String)`, `List<Store> findAllByOrderByIdAsc()` |
| `StorePolicyRepository` | `Optional<StorePolicy> findByStoreId(Long)` |
| `CatalogRepository` | `List<Catalog> findByStoreIdOrderByIdAsc(Long)`, `boolean existsBySlug(String)` |
| `CategoryRepository` | `List<Category> findAllByOrderBySortOrderAscNameAsc()`, `Optional<Category> findBySlug(String)`, `boolean existsBySlug(String)`, `boolean existsByParentId(Long)`, `List<Category> findByParentId(Long)` |
| `AuthorRepository` | `Optional<Author> findBySlug(String)`, `boolean existsBySlug(String)`, `Page<Author> findByNameContainingIgnoreCase(String, Pageable)` |
| `PublisherRepository` | same three as authors |
| `BookRepository` (+ `JpaSpecificationExecutor<Book>`) | `boolean existsByIsbn(String)`, `boolean existsBySlug(String)`, `boolean existsByAuthorId(Long)`, `boolean existsByPublisherId(Long)`, `boolean existsByCatalogId(Long)`, `boolean existsByPrimaryCategoryId(Long)`, `@Query exists book tagged with category :id` → `boolean isCategoryUsed(Long)`, counter methods of 02 §4 (`decrementStock`, `incrementStock`, `incrementCopiesSold`, `decrementCopiesSold`, `updateRating`) all `@Modifying(clearAutomatically = true, flushAutomatically = true)` |
| `ReviewRepository` | `Page<Review> findByBookIdOrderByCreatedAtDesc(Long, Pageable)`, `boolean existsByBookIdAndUserId(Long, Long)`, `Optional<Review> findByIdAndUserId(Long, Long)` |
| `WishlistItemRepository` | `List<WishlistItem> findByUserIdOrderByCreatedAtDesc(Long)`, `Optional<WishlistItem> findByUserIdAndBookId(Long, Long)`, `long deleteByUserIdAndBookId(Long, Long)` |
| `AuthorFollowRepository` | `List<AuthorFollow> findByUserIdOrderByCreatedAtDesc(Long)`, `boolean existsByUserIdAndAuthorId(Long, Long)`, `long deleteByUserIdAndAuthorId(Long, Long)`, `long countByAuthorId(Long)` |
| `CartRepository` | `Optional<Cart> findByUserId(Long)` (with `@EntityGraph(attributePaths = {"items", "items.book"})`) |
| `CartItemRepository` | `JpaRepository<CartItem, Long>` |
| `CouponRepository` | `Optional<Coupon> findByCodeIgnoreCase(String)`, `boolean existsByCodeIgnoreCase(String)`, `@Query active & valid at :now & (usageLimit null or usedCount < usageLimit)` → `List<Coupon> findAvailable(Instant now)` |
| `CouponRedemptionRepository` | `long countByCouponIdAndUserId(Long, Long)`, `Optional<CouponRedemption> findByOrderId(Long)` |
| `OrderRepository` (+ `JpaSpecificationExecutor<Order>`) | `Page<Order> findByUserIdOrderByPlacedAtDesc(Long, Pageable)`, `Page<Order> findByUserIdAndStatusOrderByPlacedAtDesc(Long, OrderStatus, Pageable)`, `Optional<Order> findByIdAndUserId(Long, Long)`, `boolean existsByOrderNumber(String)` |
| `OrderItemRepository` | `@Query` `boolean hasPurchased(Long userId, Long bookId, Collection<OrderStatus> statuses)` |
| `OrderStatusHistoryRepository` | `List<OrderStatusHistory> findByOrderIdOrderByChangedAtAscIdAsc(Long)` |
| `PaymentRepository` | `List<Payment> findByOrderIdOrderByInitiatedAtDescIdDesc(Long)`, `Optional<Payment> findByIdAndUserId(Long, Long)`, `Optional<Payment> findFirstByOrderIdAndStatusOrderByCompletedAtDesc(Long, PaymentStatus)` |
| `RefundRepository` | `List<Refund> findByPaymentIdOrderByCreatedAtAsc(Long)` |
| `WalletRepository` | `Optional<Wallet> findByUserId(Long)` |
| `WalletTransactionRepository` | `Page<WalletTransaction> findByWalletIdOrderByCreatedAtDescIdDesc(Long, Pageable)` |
| `GiftPointTransactionRepository` | `Page<GiftPointTransaction> findByWalletIdOrderByCreatedAtDescIdDesc(Long, Pageable)` |
| `ShipmentRepository` | `List<Shipment> findByOrderIdOrderByCreatedAtAscIdAsc(Long)`, `Optional<Shipment> findByTrackingNumber(String)`, `Optional<Shipment> findFirstByOrderIdAndType(Long, ShipmentType)` |

7. **Test support** (`src/test/java/com/bookworm/bookstore/support/`; as built also `TestPolicies.defaultPolicy()` (seed policy snapshot for unit tests), `AuthSupport.bearer(token)`, `TestUsers.login(...)` / `uniqueEmail()`; `TestUsers` needs WP1's auth endpoints): `@IntegrationTest` meta-annotation (`@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Import(TestClockConfiguration.class)`); `MutableClock` (`@Primary` Clock bean, starts at **2026-12-07T04:30:00Z = Mon 10:00 IST**, methods `advance(Duration)`, `reset()`); `AuthSupport` (MockMvc request post-processors `asCustomer(Long userId)`, `asAdmin(Long userId)` using `SecurityMockMvcRequestPostProcessors.jwt()` with `roles` claim and `ROLE_*` authorities); `SeedData` constants (emails, passwords, seed ISBNs/slugs, coupon codes) and helper `TestUsers.register(mockMvc, email)` returning `(userId, token)` for tests needing a fresh user.
8. WP0 tests: context loads on H2 (`BookstoreApiApplicationTests`); `PricingCalculatorTest` (incl. the 01 §5 worked example → 417.90 / 4 points); `CouponEvaluatorTest`; `DeliveryEstimatorTest`; `MaskingUtilTest` (Luhn); `JwtServiceTest` (issue + decode round trip, revoked token rejected); `SecurityMatrixTest` (no controllers exist yet, so assert on the filter chain only: `/actuator/health` 200 without token; `/api/v1/cart` 401 ProblemDetail `UNAUTHORIZED`; `/api/v1/admin/stores` 403 ProblemDetail `FORBIDDEN` with a customer `jwt()`; `/api/v1/books` without token is *not* 401 (404 is fine until WP2 exists)); `SeedDataTest` (26 books, 23 categories, BCrypt hashes match `Admin@123`/`Reader@123`).

**Acceptance:** `./mvnw clean verify` green without PostgreSQL; `./mvnw spring-boot:run` starts against PostgreSQL :5434, tables created, seed present, restart is idempotent (counts unchanged); `/swagger-ui.html` loads; `/actuator/health` UP; unauthenticated `/api/v1/cart` returns 401 `application/problem+json` with `code=UNAUTHORIZED`.

---

### WP1 — Identity & Addresses (FR-01…07)

**Owns:** `user/web/{AuthController, AddressController}`, `user/service/{AuthService, UserService, AddressService}`, `user/dto/*` (`RegisterRequest`, `LoginRequest`, `AuthResponse`, `UserProfileResponse`, `UpdateProfileRequest`, `AddressRequest`, `AddressResponse`), tests under `src/test/java/.../user/**`.

**Endpoints:** `POST /auth/register`, `POST /auth/login`, `POST /auth/logout`, `GET|PUT /auth/me`, `GET|POST /addresses`, `GET|PUT|DELETE /addresses/{addressId}`, `PUT /addresses/{addressId}/default`.

**Rules:** email trimmed + lower-cased; duplicate → 409 `EMAIL_ALREADY_REGISTERED`; password policy per openapi; publish `UserRegisteredEvent` after saving; register returns 201 + token. Login failures (unknown email, wrong password, disabled) → 401 `INVALID_CREDENTIALS` "Invalid email or password". Logout stores `RevokedToken(jti, userId, exp)`; idempotent. Phone returned as `+91XXXXXXXXXX`. Address: first address auto-default; `makeDefault=true` or `PUT …/default` clears others; deleting the default promotes the most recent remaining; country forced to `India`.

**Acceptance:** register→login→me→logout→me(401 `TOKEN_REVOKED`) works with **real** tokens; address ownership enforced (other user's id → 404); validation errors list fields (`pincode`, `phone`).

---

### WP2 — Catalog Browse (FR-10…19, FR-21)

**Owns:** `catalog/web/{CategoryController, BookController, SectionController, AuthorController, PublisherController}`, `catalog/service/{CategoryService, BookSearchService, BookSearchQuery, BookQueryService, RelatedBooksService, SectionService, AuthorService, PublisherService}`, `catalog/dto/*` (`CategoryResponse`, `RelatedBooksResponse`, `AuthorSummaryResponse`, `AuthorDetailResponse`, `PublisherResponse`), tests under `.../catalog/**`.

**Endpoints:** `GET /categories`, `GET /categories/{slug}`, `GET /books`, `GET /books/{bookId}`, `GET /books/{bookId}/related`, `GET /sections/recommended`, `GET /sections/bestsellers`, `GET /sections/new-launches`, `GET /authors`, `GET /authors/{authorId}`, `GET /authors/{authorId}/books`, `GET /publishers`, `GET /publishers/{publisherId}`, `GET /publishers/{publisherId}/books`.

**Rules:**
* Visibility everywhere through `BookAccessGuard` (guests: active books in active PUBLIC catalogs; authenticated: + MEMBERS_ONLY).
* Search (`BookSearchQuery`, JPA Criteria): `q` → `lower(title) like %q%` OR `lower(author.name) like %q%` OR `lower(shortDescription) like %q%`; `category` slug → that category id + its children ids, filter `book.id in (select bc.book_id …)` (subquery, no row duplication); other filters straightforward; `minPrice > maxPrice` → 400. Sorts: `relevance` = with `q`: `CASE lower(title)=q →0, like q% →1, like %q% →2, else 3`, then `copiesSold desc`; without `q`: `copiesSold desc, ratingAverage desc`; `price_asc|price_desc`; `rating` (= ratingAverage desc, ratingCount desc); `newest` (publishedDate desc); `bestselling` (copiesSold desc). Always final tie-breaker `id asc`.
* Category `bookCount` = visible active books tagged with it (via `book_categories`).
* Book detail 404 when not visible.
* Related (`limit` default 4) per FR-14; relatedReads: same author or sharing a `showInMenu` category, same-author first, then rating; upSell: same primary category, `price > p && price <= 2p`, rating desc; crossSell: books co-occurring with this book in orders whose status `isPaid()` (count desc), filled with same parent category & different author by copiesSold desc. The three lists are disjoint and exclude the book.
* Sections (`limit` default 10): recommended / bestsellers / new launches exactly as FR-15…17 (paid statuses = `OrderStatus.isPaid()`; "this month" = first day of current month in Asia/Kolkata from `Clock`). Recommended scoring: +3 if author ∈ (authors of purchased books ∪ followed authors ∪ wishlisted books' authors), +1 per shared `showInMenu` category with purchased/wishlisted books; exclude purchased; sort score desc, ratingAverage desc, copiesSold desc, id; fill with top-rated.
* Author detail `followerCount` from `AuthorFollowRepository.countByAuthorId`, `followedByMe` false for guests.

**Acceptance:** with seed data and test clock (2026-12-07): `GET /categories` returns 23 items, sidebar items in wireframe order; guest `GET /books?category=self-help` returns 5 books (members-only Collector's edition excluded) and the reader sees 6; `GET /sections/bestsellers` (guest) first three = The Midnight Hour, Beneath the Stars, The Final Frontier; `GET /sections/new-launches` (guest) first four = The Lost Kitten, Joy of Minimalism, The Vanishing House, Ink and Thunder (in that order), the rest filled newest-first; reader's `GET /sections/recommended` first item = Meditations for the Modern Mind and excludes Joy of Minimalism; `GET /books/{joy}` shows breadcrumb [Non-Fiction, Self-help], copiesSold 145, publisher ABC Publishers, `estimatedDeliveryDate` 2026-12-10.

---

### WP3 — Store & Catalog Administration (FR-80…84, public store policy)

**Owns:** `store/web/StorePolicyController` (public `GET /store/policy`), `store/service/StoreQueryService`, `store/dto/*` (`StoreResponse`, `StoreRequest`, `StorePolicyResponse`, `StorePolicyRequest`, `CatalogResponse`, `CatalogRequest`), `admin/store/{web,service}/**` (`AdminStoreController`, `AdminCatalogController`, `AdminStoreService`), `admin/catalog/{web,service,dto}/**` (`AdminBookController`, `AdminCategoryController`, `AdminAuthorController`, `AdminPublisherController`, `AdminBookService`, `AdminCategoryService`, `AdminAuthorService`, `AdminPublisherService`, request records `BookRequest`, `StockUpdateRequest`, `CategoryRequest`, `AuthorRequest`, `PublisherRequest`), tests under `.../store/**` and `.../admin/**`.

**Endpoints:** `GET /store/policy`; `/admin/stores` (GET, POST), `/admin/stores/{storeId}` (GET, PUT), `/admin/stores/{storeId}/policy` (GET, PUT), `/admin/stores/{storeId}/catalogs` (GET, POST), `/admin/catalogs/{catalogId}` (PUT, DELETE); `/admin/books` (GET, POST), `/admin/books/{bookId}` (GET, PUT, DELETE), `/admin/books/{bookId}/stock` (PATCH); `/admin/categories` (POST), `/admin/categories/{categoryId}` (PUT, DELETE); `/admin/authors` (POST), `/admin/authors/{authorId}` (PUT, DELETE); `/admin/publishers` (POST), `/admin/publishers/{publisherId}` (PUT, DELETE).

**Rules:** slugs from `SlugUtil` when omitted; duplicates → 409 `SLUG_ALREADY_EXISTS` / `ISBN_ALREADY_EXISTS`; store code duplicate → 409 `SLUG_ALREADY_EXISTS`. Creating a store also creates its default `StorePolicy`. `makeDefault=true` unsets the flag on all other stores (exactly one default; un-defaulting the only default via `makeDefault=false` is ignored). Unknown referenced ids (catalog/author/publisher/category/parent) → 404. Book `categories` = `{primary} ∪ categoryIds`. DELETE book → `active=false`. Category delete blocked (409 `RESOURCE_IN_USE`) if it has children, is a primary category or tag of any book; author/publisher delete blocked if any book references it; catalog delete blocked (409 `CATALOG_NOT_EMPTY`) if it has books. Category may not be its own parent (400).

**Acceptance:** customer token on any `/admin/**` → 403 ProblemDetail; create book → visible in `GET /books` (WP0 search via direct repository check in tests); soft-deleted book → 404 on public detail; policy update changes `GET /store/policy`.

---

### WP4 — Reviews, Wishlist & My Writers (FR-20, FR-25…30)

**Owns:** `review/{web,service,dto}/**` (`ReviewController`, `ReviewService`, `RatingCalculator`, `ReviewRequest`, `ReviewResponse`), `wishlist/{web,service,dto}/**` (`WishlistController`, `WriterFollowController`, `WishlistService`, `WriterFollowService`, `WishlistAddRequest`, `WishlistItemResponse`), tests under `.../review/**`, `.../wishlist/**`.

**Endpoints:** `GET|POST /books/{bookId}/reviews`, `PUT|DELETE /reviews/{reviewId}`; `GET|POST /wishlist`, `DELETE /wishlist/{bookId}`; `GET /me/writers`, `GET /me/writers/books`, `PUT|DELETE /me/writers/{authorId}`.

**Rules:** BR-REV-1/2; book must be visible (`BookAccessGuard`) for create/list/wishlist add; comment trimmed, blank → null; `verifiedPurchase` via `OrderItemRepository.hasPurchased(user, book, paid statuses except RETURNED)`; reviewerName `FirstName L.`; `mine` flag when caller is author; edit/delete own only (others → 404) except ADMIN delete any; rating update through `RatingCalculator` + `BookRepository.updateRating`. Wishlist add returns 201 first time, 200 if already present; remove idempotent 204. Follow/unfollow idempotent 204; follow unknown author → 404. `/me/writers/books` = visible books of followed authors, publishedDate desc, paginated.

**Acceptance:** second review on same book → 409 `DUPLICATE_REVIEW`; 101-char comment → 400; rating average of a seeded book (4.80 with 96 ratings) becomes 4.76 after a new 1-star review (`(4.80×96+1)/97 = 4.7608 → 4.76`); deleting it restores 4.80.

---

### WP5 — Cart & Coupons (FR-35…40, FR-45, FR-46, FR-85)

**Owns:** `cart/{web,service,dto,listener}/**` (`CartController`, `BuyAgainController`, `CartService`, `CartEventListener`, `AddCartItemRequest`, `UpdateCartItemRequest`, `CartResponse`, `CartItemResponse`, `CartCountResponse`, `BuyAgainResponse`), `coupon/{web,service,dto,listener}/**` (`CouponController`, `AdminCouponController`, `CouponService`, `CouponEventListener`, `CouponPublicResponse`, `CouponResponse`, `CouponRequest`, `CouponValidateRequest`, `CouponValidationResponse`), tests under `.../cart/**`, `.../coupon/**`.

**Endpoints:** `GET|DELETE /cart`, `GET /cart/count`, `POST /cart/items`, `PUT|DELETE /cart/items/{bookId}`, `POST /orders/{orderId}/buy-again`; `GET /coupons`, `POST /coupons/validate`; `/admin/coupons` (GET, POST), `/admin/coupons/{couponId}` (GET, PUT, DELETE).

**Rules:** cart created lazily on first write; `GET /cart` for a user without cart returns empty cart (no insert). BR-CRT-1: add increments existing quantity; resulting quantity > `maxQtyPerItem` → 422 `QUANTITY_LIMIT_EXCEEDED`; EBOOK > 1 → 422 `QUANTITY_LIMIT_EXCEEDED`; > stock → 422 `OUT_OF_STOCK`; invisible book → 404. Cart summary = `PricingCalculator.calculate(lines, null, 0, 0, 0, REGIONAL-or-DIGITAL, policy)`; `CartItemResponse.inStock/availableQuantity` reflect current stock; lines whose book became inactive are still shown with `inStock=false`. Buy-again: order must be own (404); each item: invisible → skipped `UNAVAILABLE`; stock 0 → `OUT_OF_STOCK`; quantity capped by limits/stock (if capped to 0 → `QUANTITY_LIMIT_EXCEEDED`), else added. Coupon validate: uses caller cart subtotal; empty cart → `valid=false, reasonCode=CART_EMPTY`; per-user count from `CouponRedemptionRepository`. Coupon admin: code upper-cased; duplicate → 409 `COUPON_CODE_EXISTS`; `validTo <= validFrom` or PERCENT > 100 → 400; DELETE sets `active=false`. Listeners: `OrderPlacedEvent` → delete all cart items of user; if `couponId != null` insert `CouponRedemption(order, user, discount)` and `usedCount+1`. `OrderStatusChangedEvent(to=CANCELLED)` → delete redemption of that order (if any) and `usedCount-1`.

**Acceptance:** reader adds Joy of Minimalism + The Art of Focus → summary subtotal 548.00, tax 27.40, delivery 0.00, total 575.40; `POST /coupons/validate {"code":"WELCOME100"}` → valid, discount 100.00; with only Joy (149) → `COUPON_MIN_ORDER_NOT_MET`; `EXPIRED50` → `COUPON_EXPIRED`; 11th unit → 422.

---

### WP6 — Checkout & Orders (FR-50…58)

**Owns:** `order/{web,service,dto,listener}/**` (`CheckoutController`, `OrderController`, `AdminOrderController`, `CheckoutService`, `OrderQueryService`, `OrderStatusService`, `OrderCommandService`, `OrderMapper`, `OrderEventListener`, DTOs `CheckoutRequest`, `CheckoutPreviewResponse`, `OrderResponse`, `OrderSummaryResponse`, `OrderItemResponse`, `OrderStatusChangeResponse`, `ShippingAddressResponse`, `ChangeOrderAddressRequest`, `CancelOrderRequest`, `ReturnOrderRequest`, `OrderStatusUpdateRequest`, `PurchaseConfirmationResponse`), tests under `.../order/**`.

**Endpoints:** `POST /checkout/preview`; `GET|POST /orders`; `GET /orders/{orderId}`; `PATCH /orders/{orderId}/address`; `POST /orders/{orderId}/cancel`; `POST /orders/{orderId}/return`; `GET /orders/{orderId}/confirmation`; `GET /admin/orders`; `GET /admin/orders/{orderId}`; `PATCH /admin/orders/{orderId}/status`.

**Place order algorithm (one transaction):**
1. Cart of user (`CartRepository.findByUserId`); missing/empty → 422 `CART_EMPTY`.
2. Address `findByIdAndUserId` → 404.
3. Each line: book visible & active else 422 `OUT_OF_STOCK` ("<title> is no longer available"); `quantity <= stock` else 422 `OUT_OF_STOCK`.
4. `policy = PolicyProvider.current()`; `allDigital` = all lines EBOOK; `zone = DeliveryEstimator.resolveZone(address.pincode, policy.warehousePincode, allDigital)`.
5. Coupon (optional, code trimmed/upper-cased): unknown → 422 `COUPON_INVALID`; else `CouponEvaluator.requireDiscount(coupon, subtotal, redemptionsOfUser, now)`.
6. Points: `availablePoints` from `WalletRepository.findByUserId` (0 if none); `PricingCalculator.calculate(...)` validates the redeem.
7. Build `Order` (snapshot amounts, address, zone, `estimatedDeliveryDate = DeliveryEstimator.estimate(max deliveryDays of physical lines, zone)`, `placedAt = now`, `orderNumber` unique — regenerate on collision), items (snapshots), first history row (`null → PENDING_PAYMENT`, "Order placed", changedBy = user).
8. `BookRepository.decrementStock` per line; 0 rows → 422 `OUT_OF_STOCK`.
9. Save, publish `OrderPlacedEvent`, return 201 `OrderResponse`.

`/checkout/preview` runs steps 1–6 and returns the breakdown without writing.

**OrderStatusService.transition(order, target, actorUserId, note)** — validates `from.canTransitionTo(target)` else 422 `INVALID_STATUS_TRANSITION`; sets timestamps; applies WP6 side-effects of 02 §3.1 (stock restore on CANCELLED/RETURNED; `copiesSold` +qty on CONFIRMED, −qty on CANCELLED-from-CONFIRMED and RETURNED; `pointsEarned = PricingCalculator.pointsToEarn(total)` on CONFIRMED); appends history; publishes `OrderStatusChangedEvent`.

**Rules:** customer cancel per BR-ORD-2 (status check first → `INVALID_ORDER_STATE`, then window → `CANCELLATION_WINDOW_EXPIRED`); return per BR-ORD-3 (`INVALID_ORDER_STATE` / `RETURN_WINDOW_EXPIRED`); admin PATCH allowed targets SHIPPED, DELIVERED, CANCELLED (no window), RETURNED; other values → 400. Address change per FR-54 (re-run zone/charge/ETA; PENDING_PAYMENT → recompute delivery charge, tax unchanged, total; CONFIRMED → only if new delivery charge equals old else 422 `ADDRESS_CHANGE_REPRICES_ORDER`; other statuses → `INVALID_ORDER_STATE`). `canCancel`/`canReturn`/deadlines computed from clock + policy. `paymentStatus` = latest payment's status (read `PaymentRepository`). Confirmation: order `isPaid()` else 422 `INVALID_ORDER_STATE`; message exactly `Your purchase of the following reads is successful`; payment = latest SUCCESS or REFUNDED payment. Listener: `PaymentSucceededEvent` → `transition(order, CONFIRMED, null, "Payment successful")` (only if order is PENDING_PAYMENT; otherwise log WARN and do nothing). History & lists newest first; admin list filters `status`, `userId`.

**Acceptance:** worked example of 01 §5 via `POST /orders` → total 417.90, stock of both books −1, cart emptied (WP5 listener present in full build; in WP6 isolated tests assert the event was published using `@RecordApplicationEvents`); cancel at +47h OK, at +49h → 422 `CANCELLATION_WINDOW_EXPIRED` (MutableClock); admin CONFIRMED→DELIVERED directly → 422 `INVALID_STATUS_TRANSITION`.

---

### WP7 — Payments, Wallet & Gift Points (FR-60…65)

**Owns:** `payment/{web,service,dto,listener}/**` (`PaymentController`, `PaymentService`, `SimulatedPaymentGateway`, `GatewayResult`, `RefundService`, `PaymentEventListener`, DTOs `InitiatePaymentRequest`, `CompletePaymentRequest`, `CardDetailsRequest`, `PaymentResponse`, `RefundResponse`), `wallet/{web,service,dto,listener}/**` (`WalletController`, `WalletService`, `GiftPointService`, `WalletEventListener`, DTOs `WalletResponse`, `TopUpRequest`, `WalletTransactionResponse`, `PointTransactionResponse`), tests under `.../payment/**`, `.../wallet/**`.

**Endpoints:** `POST /payments`, `GET /payments/{paymentId}`, `POST /payments/{paymentId}/complete`, `GET /orders/{orderId}/payments`; `GET /wallet`, `POST /wallet/top-up`, `GET /wallet/transactions`, `GET /wallet/points/transactions`.

**Rules:**
* Initiate: order own (404) and `PENDING_PAYMENT` (else 422 `INVALID_ORDER_STATE`); payment INITIATED, `amount = order.totalAmount`, `transactionRef` generated, 201.
* Complete: own payment (404); not INITIATED → 409 `PAYMENT_ALREADY_COMPLETED`; order no longer PENDING_PAYMENT → 422 `INVALID_ORDER_STATE`; details required per method (`card` for CREDIT/DEBIT, `upiId` for UPI) else 422 `PAYMENT_METHOD_DETAILS_REQUIRED`; Luhn failure or expiry in the past (`YearMonth` vs clock) → 400 `VALIDATION_FAILED` with field errors `card.cardNumber` / `card.expiry`. Gateway BR-PAY-1. Store masked data only (BR-PAY-3, NFR-02). WALLET: debit with `WalletTransaction(PAYMENT, -amount, reference=orderNumber)`; insufficient → FAILED "Insufficient wallet balance" (no debit). SUCCESS → `completedAt`, publish `PaymentSucceededEvent`. Always 200 with the payment.
* Refund listener (`OrderStatusChangedEvent` to CANCELLED or RETURNED): find SUCCESS payment (none → no-op); create `Refund(amount = payment.amount, destination = WALLET for WALLET payments else ORIGINAL_METHOD, ref, reason "Order cancelled"/"Order returned")`; WALLET → credit wallet (`REFUND` txn); payment → REFUNDED.
* Wallet listener: `UserRegisteredEvent` → wallet (0.00, welcome bonus) + `WELCOME_BONUS` txn; `OrderPlacedEvent.pointsRedeemed > 0` → debit (`REDEEM`, −n, orderId) or 422 `POINTS_INSUFFICIENT`; `OrderStatusChangedEvent`: to CONFIRMED and `order.pointsEarned > 0` → `EARN`; to CANCELLED/RETURNED → `RESTORE +pointsRedeemed` (if >0) and, when `from.isPaid()` and `pointsEarned > 0`, `REVERSAL −min(pointsEarned, balance)` (skip zero).
* `WalletService.getOrCreate(userId)` creates a zero wallet lazily for legacy users.
* Top-up 1.00–50000.00 → `TOP_UP` txn.
* Every ledger row records `balanceAfter`.

**Acceptance:** card `4111111111111111` → SUCCESS, masked `XXXX-XXXX-XXXX-1111`, VISA; `4000000000000002` → FAILED "Card declined by issuer", order stays PENDING_PAYMENT and a new payment can be initiated; `4111111111111112` → 400; wallet payment of 417.90 by reader → wallet 1582.10; cancelling that order → refund to wallet, wallet back to 2000.00, payment REFUNDED; repeated complete → 409. DB check: `payments` has no column holding the full card number.

---

### WP8 — Shipping (FR-70…72)

**Owns:** `shipping/{web,service,dto,listener}/**` (`ShippingController`, `ShipmentController`, `ShippingQuoteService`, `ShipmentService`, `ShipmentEventListener`, DTOs `ShippingQuoteRequest`, `ShippingQuoteResponse`, `ShipmentResponse`), tests under `.../shipping/**`.

**Endpoints:** `POST /shipping/quote`, `GET /shipping/estimate`, `GET /orders/{orderId}/shipments`, `GET /shipments/track/{trackingNumber}`.

**Rules:** quote with explicit items (books must be visible, else 404) or, when `items` omitted, the authenticated caller's cart (guest without items → 400 `VALIDATION_FAILED` field `items`; empty cart → 422 `CART_EMPTY`); zone/charge/ETA from `DeliveryEstimator` + `PricingCalculator.deliveryCharge`; carrier `BookWorm Express` or `DIGITAL`. Shipment list/track: owner or ADMIN else 404. Listener per 02 §3.1: CONFIRMED → FORWARD shipment (skip if exists) with order's zone, `deliveryCharge`, `ship_pincode`, `estimatedDeliveryDate`, tracking number; SHIPPED → IN_TRANSIT + shippedAt; DELIVERED → DELIVERED + deliveredAt; CANCELLED → forward CANCELLED + cancelledAt (if exists and not delivered); RETURN_REQUESTED → RETURN shipment CREATED, charge 0, ETA today+3 (Sunday shift), carrier `BookWorm Express`; RETURNED → return shipment DELIVERED.

**Acceptance (test clock Mon 2026-12-07):** quote `pincode=560034` with Joy (2 days) → LOCAL, charge 30.00 (subtotal 149 < 499), ETA 2026-12-09; `400001` → NATIONAL, 80.00, ETA 2026-12-11; Joy + The Art of Focus to `400001` → charge 0.00 (548 ≥ 499); eBook only → DIGITAL, 0.00, ETA 2026-12-07; ETA that lands on Sunday shifts to Monday.

---

### WP-Test — Cross-module integration & smoke (after Wave 2 merge)

**Owns:** `src/test/java/com/bookworm/bookstore/it/**`, `bookstore-api/scripts/smoke-test.sh`.

Implements the journey tests and the curl smoke script exactly as specified in `04-test-plan.md` §4–§5, fixes nothing in `src/main` (reports defects to the owning WP / lead instead), and produces a coverage table FR → test in the PR description.

**Acceptance:** `./mvnw clean verify` green; `scripts/smoke-test.sh` exits 0 against a running app on PostgreSQL.

---

### WP-QA/Docs — Contract check, README, PR

**Owns:** `bookstore-api/README.md` (or repo-root `README.md`), `docs/` updates (only to record as-built deviations approved by the lead), `bookstore-api/http/bookworm.http` (optional request collection).

**Tasks:** compare `/v3/api-docs` with `docs/openapi.yaml` (every path+method present, same status codes; list any differences); run the app on PostgreSQL and the smoke script; verify data in DB with `psql` queries from 04 §5; write README (prerequisites, `docker run` for Postgres on 5434, `./mvnw clean install`, `./mvnw spring-boot:run`, Swagger URL, seed logins, test cards, pricing rules summary, how to run tests and smoke script); create the PR `feature/api-implementation → main` with summary, endpoint table, link to `docs/openapi.yaml` and Swagger, test evidence.

**Acceptance:** README steps work from a clean clone; PR description complete.

---

## 8. Git workflow

1. `main`: initial commit with the generated skeleton + `docs/` (lead).
2. `git checkout -b feature/api-implementation`; WP0 commits here; tag `wp0-done`.
3. Wave 2: `git worktree add ../wt-wpN -b wp/N-<name> wp0-done` per agent; agents commit only owned files with messages `WPn: <summary>`.
4. Lead merges `wp/*` into `feature/api-implementation` (fast, conflict-free), runs `./mvnw clean verify`.
5. WP-Test, WP-QA commit on `feature/api-implementation`; push and open PR to `main` with API docs. (The GitHub remote for this project must be configured by the user; do not push to any other repository.)
