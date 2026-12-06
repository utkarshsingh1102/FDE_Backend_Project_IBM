# 06 - Deployment

How to run Book Worm locally, the configuration it reads, how to check it is healthy, and (as guidance only) how it could be deployed to a managed OpenShift cluster.

> Only the local deployment (sections 1-4) has been performed and verified. Section 5 is guidance; **no cloud deployment was carried out**.

## 1. Local deployment

### 1.1 Database

```bash
docker run -d --name bookworm-postgres \
  -e POSTGRES_DB=bookworm -e POSTGRES_USER=bookworm -e POSTGRES_PASSWORD=bookworm \
  -p 5434:5432 postgres:16-alpine
```

The container maps host port **5434** (not 5432) because that is the application default. Without Docker, install PostgreSQL 16 natively, create role/database `bookworm`, and set `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` (see the README, "Database setup").

`schema.sql` and `data.sql` are applied by the application at every start (`spring.sql.init.mode=always`). Both are idempotent, so restarts are safe and need no manual migration.

### 1.2 Application (from source)

```bash
cd bookstore-api
./mvnw clean install
./mvnw spring-boot:run
```

### 1.3 Application (packaged jar)

```bash
cd bookstore-api
./mvnw clean package
java -jar target/bookstore-api-0.0.1-SNAPSHOT.jar
```

Override configuration with environment variables, for example:

```bash
DB_URL=jdbc:postgresql://localhost:5434/bookworm \
BOOKWORM_JWT_SECRET='replace-with-at-least-32-random-bytes' \
SERVER_PORT=8080 \
java -jar target/bookstore-api-0.0.1-SNAPSHOT.jar
```

## 2. Configuration

Read from `bookstore-api/src/main/resources/application.properties`. Every Spring property can also be overridden by the usual environment-variable form (for example `SPRING_JPA_OPEN_IN_VIEW`).

| Environment variable | Property | Default | Notes |
|---|---|---|---|
| `SERVER_PORT` | `server.port` | `8080` | |
| `DB_URL` | `spring.datasource.url` | `jdbc:postgresql://localhost:5434/bookworm` | |
| `DB_USERNAME` | `spring.datasource.username` | `bookworm` | |
| `DB_PASSWORD` | `spring.datasource.password` | `bookworm` | Use a secret store outside local development |
| `BOOKWORM_JWT_SECRET` | `bookworm.security.jwt.secret` | dev-only default in the properties file | **Required to change in any shared environment.** The application refuses to start if it is shorter than 32 bytes |
| - | `bookworm.security.jwt.issuer` | `bookworm-api` | |
| - | `bookworm.security.jwt.expiry-minutes` | `60` | |
| - | `bookworm.cors.allowed-origins` | `http://localhost:3000,http://localhost:5173` | Comma-separated front-end origins |
| - | `bookworm.timezone` | `Asia/Kolkata` | Used for delivery dates and business dates |
| - | `springdoc.swagger-ui.path` | `/swagger-ui.html` | |
| - | `management.endpoints.web.exposure.include` | `health,info` | Only these actuator endpoints are exposed |

Seed accounts (`admin@bookworm.in`, `reader@bookworm.in`) are loaded by `data.sql` on every start. They are development credentials; remove or change them before exposing an environment to real users.

## 3. Health checks and verification

| Check | Command | Expected |
|---|---|---|
| Liveness/health | `curl -s http://localhost:8080/actuator/health` | `{"status":"UP", ...}` (includes the database indicator) |
| Info | `curl -s http://localhost:8080/actuator/info` | `200` |
| API docs | `curl -s http://localhost:8080/v3/api-docs` | OpenAPI JSON, paths under `/api/v1` |
| Swagger UI | open <http://localhost:8080/swagger-ui.html> | UI loads |
| Public endpoint | `curl -s http://localhost:8080/api/v1/categories` | `200` with categories |
| Auth | `curl -s -X POST http://localhost:8080/api/v1/auth/login -H 'Content-Type: application/json' -d '{"email":"reader@bookworm.in","password":"Reader@123"}'` | `200` with `accessToken` |
| Protected endpoint without token | `curl -si http://localhost:8080/api/v1/cart` | `401` ProblemDetail |

For a scripted end-to-end check against PostgreSQL use the smoke test (`bookstore-api/scripts/smoke-test.sh`, specified in [`04-test-plan.md`](04-test-plan.md) section 5).

## 4. Troubleshooting

| Symptom | Likely cause / fix |
|---|---|
| `Connection refused` on startup | PostgreSQL not running or wrong port; default is **5434** |
| `password authentication failed` | `DB_USERNAME` / `DB_PASSWORD` differ from the container's `POSTGRES_*` values |
| `bookworm.security.jwt.secret ... must be at least 32 bytes` | `BOOKWORM_JWT_SECRET` too short |
| Port 8080 in use | Set `SERVER_PORT` |
| Browser front-end blocked by CORS | Add its origin to `bookworm.cors.allowed-origins` |
| Fresh database wanted | `docker rm -f bookworm-postgres` and run the `docker run` command again |

## 5. Optional: deploying to OpenShift (ROSA / ROKS) - guidance only

Not performed for this submission. The application is a stateless Spring Boot service plus a PostgreSQL database, which maps cleanly onto OpenShift on AWS (ROSA) or IBM Cloud (ROKS). A suggested approach:

1. **Container image.** Build a jar with `./mvnw clean package` and a small Dockerfile on a Java 17 JRE base image (for OpenShift, run as a non-root user and listen on 8080). Push to the cluster's internal registry or another registry. No Dockerfile is included in this repository.
2. **Database.** Prefer a managed PostgreSQL (Amazon RDS for PostgreSQL on ROSA, IBM Cloud Databases for PostgreSQL on ROKS) over running Postgres in-cluster. Create database/user `bookworm` (or other names) and note the JDBC URL. A StatefulSet with a persistent volume is an acceptable fallback for a demo.
3. **Secrets and config.** Store `DB_PASSWORD` and `BOOKWORM_JWT_SECRET` in an OpenShift `Secret`; put `DB_URL`, `DB_USERNAME`, `SERVER_PORT` and CORS origins in a `ConfigMap`; inject both as environment variables in the Deployment.
4. **Deployment and service.** A `Deployment` (replicas 2+, since the service is stateless; JWT validation only needs the shared secret) and a `Service` on port 8080.
5. **Probes.** Use `/actuator/health` for readiness and liveness (initial delay of a few tens of seconds for startup and SQL initialisation).
6. **Route / TLS.** Expose with an edge-terminated `Route` so the API is served over HTTPS; set the front-end origin in the CORS configuration.
7. **Startup SQL.** Because `data.sql` runs on every start, seed accounts will exist in the target database; change their passwords or remove them for non-demo use.
8. **Operational notes.** Only `health` and `info` are exposed by Actuator. Logs go to stdout for the platform log collector. Sizing was not benchmarked.

Alternative path: build and deploy from Git with OpenShift Source-to-Image (Java builder) or a Tekton/GitHub Actions pipeline.
