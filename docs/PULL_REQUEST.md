# feat: Book Worm e-bookstore REST API (`feature/api-implementation` -> `main`)

## Summary

Implements the complete backend for the Book Worm e-bookstore as specified in `docs/` (requirements, data model, OpenAPI contract, implementation plan). Built with Spring Boot 4.0.10 / Java 17 on PostgreSQL 16, using self-issued HMAC JWTs through Spring Security's resource server. It was produced through an AI-assisted workflow: requirements analysis, data model, OpenAPI spec, parallel implementation by work packages, tests, QA, and this PR.

What is covered, by customer journey:

- **Identity:** register (welcome bonus), login, logout (token revocation), profile, address book
- **Catalog:** category tree, book search/filter/sort, authors and publishers as brands, home sections (recommended, bestsellers, new launches), related books, reviews, wishlist, followed writers
- **Product detail:** tentative delivery date from the shared delivery estimator
- **Cart and coupons:** add/update/remove, limits and stock checks, coupon list and validation
- **Checkout and orders:** price preview (coupon, gift points, 5% GST, delivery by zone), place order, confirmation, history, buy again, cancellation within 48 hours, returns
- **Payments:** credit/debit card, UPI and wallet through a simulated gateway; automatic refunds; wallet top-up and gift points ledger
- **Shipping:** quote/estimate, shipments, tracking
- **Admin:** CRUD for books, authors, publishers, categories, coupons, stores, policies and catalogs; stock and order-status management

Architecture: modular monolith; cross-module side effects only through Spring application events (see README, "Architecture").

## API documentation

| Resource | Location |
|---|---|
| Swagger UI (running app) | <http://localhost:8080/swagger-ui.html> |
| Generated OpenAPI JSON | <http://localhost:8080/v3/api-docs> |
| Contract of record | [`docs/openapi.yaml`](openapi.yaml) |
| Insomnia collection | [`docs/api-collection/bookworm-insomnia.json`](api-collection/bookworm-insomnia.json) |
| Overview, setup, rules | [`README.md`](../README.md) |
| Requirements / data model / plan / test plan | [`01`](01-requirements-analysis.md), [`02`](02-data-model.md), [`03`](03-implementation-plan.md), [`04`](04-test-plan.md) |
| Deployment | [`06-deployment.md`](06-deployment.md) |

Base URL: `http://localhost:8080/api/v1`. Errors are RFC 7807 `ProblemDetail` with a `code` property.

## How to test

Automated (no database or Docker needed; tests use in-memory H2):

```bash
cd bookstore-api
./mvnw clean verify
```

Manual, against PostgreSQL:

```bash
docker run -d --name bookworm-postgres -e POSTGRES_DB=bookworm -e POSTGRES_USER=bookworm \
  -e POSTGRES_PASSWORD=bookworm -p 5434:5432 postgres:16-alpine
cd bookstore-api
./mvnw spring-boot:run
```

1. Open Swagger UI, call `POST /auth/login` with `reader@bookworm.in` / `Reader@123` (admin: `admin@bookworm.in` / `Admin@123`), then **Authorize** with the `accessToken`.
2. Walk the journey: browse `GET /books` -> `GET /books/{id}` -> `POST /cart/items` -> `POST /addresses` -> `POST /checkout/preview` -> `POST /orders` -> `POST /payments` -> `POST /payments/{id}/complete` -> `GET /orders/{id}/confirmation` -> `POST /orders/{id}/cancel`.
3. Payment outcomes: card `4111111111111111` succeeds, card ending `0002` is declined; UPI id starting with `fail` is declined; wallet fails when the balance is insufficient.
4. Optional scripted run: `bookstore-api/scripts/smoke-test.sh` against the running app (added separately; see `docs/04-test-plan.md` section 5).
5. Or import `docs/api-collection/bookworm-insomnia.json` into Insomnia.

Test evidence: see the CI/local output of `./mvnw clean verify` attached to this PR.

## Checklist

- [x] Code organised by feature module with layered web/service/domain/repository packages
- [x] Endpoints implemented per `docs/openapi.yaml`
- [x] Authentication and role-based authorisation (public / customer / admin) via Spring Security
- [x] Business rules implemented: pricing, coupons, gift points, tax, delivery, 48 h cancellation, refunds
- [x] Unit, slice and integration tests (H2)
- [x] Swagger UI and generated OpenAPI enabled
- [x] README with setup, run, seed accounts, test cards and rules
- [x] Insomnia API collection
- [x] Deployment guide (local verified; OpenShift section is guidance only, not performed)
- [ ] `scripts/smoke-test.sh` run against PostgreSQL (reviewer to run; added by a separate work item)
- [ ] `./mvnw clean verify` result attached
- [ ] Reviewer sign-off

## Notes for reviewers

- Seed credentials and the default JWT secret are for local development only; set `BOOKWORM_JWT_SECRET` and change seed passwords for any shared environment.
- Payments are simulated; no external provider is called.
- Schema and seed data run at startup (`schema.sql`, `data.sql`, idempotent); there is no migration tool.

🤖 Generated with [Claude Code](https://claude.com/claude-code)
