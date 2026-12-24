# Sanvi Masale — Single-Vendor E-commerce Platform

Phase 1 foundation, Phase 5.1 authentication/security hardening, Phase 6 catalog management, Phase 7 customer storefront browsing, and Phase 8 cart/checkout/orders for a
single-vendor, manufacturer-owned e-commerce platform: one centralized Spring
Boot API, three independent Next.js portals, one PostgreSQL database, Flyway
migrations, OpenAPI/Swagger documentation, Docker Compose configuration, and
environment-based configuration.

## Client demo

Needs PostgreSQL running at `DB_URL`, plus `psql`, Java 21 and Node.js.

```bash
make demo        # or ./scripts/demo.sh ; stop with Ctrl+C
```

This creates a separate `sanvi_demo` database, loads the 18 Sanvi Masale products with sample prices and stock,
starts the API, and starts any portal that is not already running.

| Portal | Address | Sign in as |
|--------|---------|------------|
| Shop | http://localhost:3000 | `customer@sanvi.local` |
| Admin | http://localhost:3001 | `admin@sanvi.local` |
| Warehouse | http://localhost:3002 | `warehouse@sanvi.local` |

The password for all three is `DEMO_PASSWORD` in `.env` (generated on first run).

**Sales analysis** (Admin → Sales analysis) covers any date range, grouped by day, week, month, quarter or year, with
comparisons, CSV download and print. So that it has data, demo mode writes about two years of *invented* orders
(numbered `SAMPLE-…`). Set `DEMO_SALES_HISTORY=false` before the first run on a fresh `sanvi_demo` database to skip them.

Walkthrough: order in the shop → **Confirm** in Admin → **Start picking**, tick items, **Mark as packed**,
**Dispatch**, **Delivered** in Warehouse. The shop's *My Orders* page follows each step.

To start over, stop the demo and drop the `sanvi_demo` database. Current status and open items:
[docs/PROJECT-STATUS.md](docs/PROJECT-STATUS.md).

## Phase 1 scope (complete)

1. Development environment inspected (Node 26 LTS, JDK 21, Maven, PostgreSQL 16).
2. Monorepo folder structure created under `single-vendor-ecommerce/`.
3. Three independent Next.js applications: customer portal, admin portal, warehouse portal.
4. Spring Boot backend generated and configured (Java 21).
5. PostgreSQL configured (Docker Compose service; verified against local PostgreSQL 16).
6. Docker Compose configured for API, database, and all three portals.
7. Environment variables configured (`.env.example` at root and per app; no secrets committed).
8. Flyway configured (baseline migration applied successfully).
9. Swagger / OpenAPI configured (`/v3/api-docs`, `/swagger-ui.html`).
10. Basic health endpoint implemented (`/api/v1/health`; reports API, database, Flyway).
11. Git initialized and `.gitignore` configured.
12. Project documentation created (architecture, database, API, development, deployment, requirements, roadmap, Phase 1 report).
13. All applications and services verified running successfully.

See `docs/PHASE-1-REPORT.md` for the completion report, including versions,
commands, health-check results, database result, Docker status, and remaining
issues.

## Technologies and versions

| Layer | Technology | Version |
|-------|------------|---------|
| Customer portal | Next.js + React + TypeScript | 16.5.3 / 19.3.1 / 5.9.3 |
| Admin portal | Next.js + React + TypeScript | 16.5.3 / 19.3.1 / 5.9.3 |
| Warehouse portal | Next.js + React + TypeScript | 16.5.3 / 19.3.1 / 5.9.3 |
| Backend | Java + Spring Boot | 21 / 4.2.1 |
| ORM | Hibernate / Spring Data JPA | 7.4.18 (managed by Boot) |
| Database | PostgreSQL | 16.16 |
| Migrations | Flyway | 12.x (via Spring Boot starter) |
| API docs | Swagger / OpenAPI | springdoc 3.3.0 |
| Infrastructure | Docker Compose | v5.8.1 CLI validated |
| Frontend CSS | Tailwind CSS | 4.3.5 |

All dependency versions are pinned in `package.json` and `backend/pom.xml`.

## Directory structure

```
single-vendor-ecommerce/
├── .env.example
├── .gitignore
├── docker-compose.yml
├── Makefile
├── README.md
├── backend/                    # Spring Boot API (port 8080)
│   ├── Dockerfile
│   ├── pom.xml
│   ├── mvnw / mvnw.cmd / .mvn/wrapper
│   ├── src/main/java/com/sanvimasale/store/
│   │   ├── SanviMasaleApplication.java
│   │   ├── config/            # AppProperties, AuthProperties, SecurityConfig, OpenApiConfig
│   │   ├── common/            # GlobalExceptionHandler
│   │   ├── auth/              # JWT/RBAC auth: controllers, services, entities, repositories, security
│   │   └── health/            # health endpoint, service, records
│   └── src/main/resources/
│       ├── application.yml
│       └── db/migration/      # V1 baseline, V2-V4 auth, V5-V6 catalog, V7 cart, V8 checkout/orders
├── apps/
│   ├── customer-portal/       # Next.js (port 3000)
│   ├── admin-portal/          # Next.js (port 3001)
│   └── warehouse-portal/      # Next.js (port 3002)
├── docs/
│   ├── BRD.md
│   ├── SRS.md
│   ├── ROLES-PERMISSIONS.md
│   ├── MODULES.md
│   ├── LIFECYCLES.md
│   ├── INTEGRATION-ARCHITECTURE.md
│   ├── ERD.md
│   ├── ARCHITECTURE.md
│   ├── DATABASE.md
│   ├── API.md
│   ├── AUTH-SECURITY.md
│   ├── DEVELOPMENT.md
│   ├── DEPLOYMENT.md
│   ├── REQUIREMENTS.md
│   ├── ROADMAP.md
│   └── PHASE-1-REPORT.md
└── .env                       # local only, gitignored (not committed)
```

## Quick start — local

Prerequisites: Java 21, Maven 3.9+ (wrapper included), Node.js 22+/26 LTS, PostgreSQL 16.

```bash
# backend environment (copy and edit passwords; never commit .env)
cp .env.example .env
# edit .env with your database credentials and a strong JWT_SECRET (>= 32 random bytes)

# backend (requires running PostgreSQL at DB_URL)
make dev-backend           # port 8080

# each portal in its own terminal
make dev-customer          # port 3000
make dev-admin             # port 3001
make dev-warehouse         # port 3002

# build everything
make build
make typecheck
make test                  # backend tests only
```

For the frontends, copy each `apps/*/.env.example` to `apps/*/.env` before running
in development so `NEXT_PUBLIC_API_URL`, `INTERNAL_API_URL`, and
`NEXT_PUBLIC_STORE_NAME` are available.

Ports:

| Service | Port | Purpose |
|---------|------|---------|
| API | 8080 | Centralized REST API |
| Customer portal | 3000 | Storefront shell + health page |
| Admin portal | 3001 | Operations console shell + health page |
| Warehouse portal | 3002 | Fulfillment workspace shell + health page |
| PostgreSQL | 5432 | Database (Compose) |

## Quick start — Docker Compose

```bash
cp .env.example .env
# set POSTGRES_PASSWORD, DB_PASSWORD, JWT_SECRET, CORS_ALLOWED_ORIGINS, NEXT_PUBLIC_STORE_NAME
make docker-config   # validates compose file without a daemon
make docker-up       # builds and starts API, DB, and all portals
make docker-down
```

Services are named `postgres`, `api`, `customer-portal`, `admin-portal`,
`warehouse-portal` on network `sanvi-masale_default`.

## Hosting the whole store as one service

The `Dockerfile` in this folder builds one image with the API and all three portals:
shop at `/`, admin at `/admin`, warehouse at `/warehouse`. On Render, leave **Root Directory**
empty, with Dockerfile Path `./Dockerfile` and build context `.`; the health check path is
`/api/v1/health`. No portal address or CORS setting is needed, because the portals call the
server that served them. The API's environment variables are listed below.

## API endpoints

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/v1/health` | API, database, and Flyway health |
| GET | `/v3/api-docs` | OpenAPI 3.1 document |
| GET | `/swagger-ui.html` | Swagger UI |

Expected health response:

```json
{
  "status": "UP",
  "application": "sanvi-masale-api",
  "version": "1.0.0",
  "environment": "local",
  "database": { "status": "UP", "latencyMs": 6, "message": "Connected" },
  "flyway": { "status": "UP", "appliedMigrations": 8, "currentVersion": "8" }
}
```

Phase 5/5.1 auth endpoints are available under `/api/v1/auth/*` and
admin user management under `/api/v1/admin/users` (SUPER_ADMIN only).
Phase 6 catalog APIs are under `/api/v1/catalog/**` (public reads) and
`/api/v1/admin/catalog/**` (admin management); Phase 8 customer APIs are under
`/api/v1/cart/**`, `/api/v1/addresses/**`, `/api/v1/checkout/**`, and
`/api/v1/orders/**` (authenticated `CUSTOMER`). See `docs/API.md` for endpoint
and CSRF details. Non-public API paths require authentication; admin/warehouse
routes require endpoint-specific permissions.

## Verification results (this environment)

- API build + tests: `BUILD SUCCESS`, 47 tests passed
- Flyway migrations applied: V1 (baseline), V2-V4 (auth), V5-V6 (catalog), V7 (cart), V8 (checkout/orders), V9 (payment tables, unused), V10 (inventory and fulfilment), V11 (sales analysis index)
- Portal builds: all three `Compiled successfully`
- TypeScript checks: all three portals pass
- API health: `UP`; database `UP`; Flyway `UP`, 11 migrations, version `11`
- Storefront: `/catalog`, `/product?item=…`, `/account`, `/cart`, `/checkout`, `/orders`
- Admin portal: `/login`, `/`, `/analytics`, `/orders`, `/products`, `/stock`, `/customers`
- Warehouse portal: `/login`, `/`, `/stock`, `/slip?order=…`
- OpenAPI JSON: `200 OK`; Swagger UI: `302` redirect
- Portal home pages: `200 OK` on ports 3000, 3011, 3012
- Portal health pages: `200 OK`, API `UP`, Flyway `UP`
- Docker Compose config: valid (`docker-compose config`)
- Docker daemon: unavailable in this sandbox; images were not built via Compose
- Git: initialized (working tree not committed)

Note: ports 3001/3002 were occupied by unrelated processes in this sandbox, so
the admin and warehouse portals were verified on 3011/3012. Compose still uses
the standard 3001/3002 mappings.

## Environment variables

Backend (root `.env` from `.env.example`): `DB_URL`, `DB_USERNAME`,
`DB_PASSWORD`, `SERVER_PORT`, `APP_ENV`, `APP_NAME`, `APP_VERSION`,
`CORS_ALLOWED_ORIGINS`, `JWT_SECRET`, `JWT_ISSUER`, `JWT_AUDIENCE`,
`JWT_ACCESS_TTL_SECONDS`, `JWT_REFRESH_TTL_SECONDS`,
`AUTH_MAX_FAILED_LOGIN_ATTEMPTS`, `AUTH_LOCKOUT_MINUTES`,
`AUTH_LOGIN_RATE_LIMIT_PER_MINUTE`, `AUTH_REFRESH_RATE_LIMIT_PER_MINUTE`,
`AUTH_TRUST_FORWARDED_HEADERS`, `AUTH_TRUSTED_PROXY_IPS`,
`AUTH_REFRESH_COOKIE_SECURE`, `AUTH_REFRESH_COOKIE_SAME_SITE`,
`BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` (one-time only).

Frontends (per `apps/*/.env.example`): `NEXT_PUBLIC_API_URL`,
`INTERNAL_API_URL`, `NEXT_PUBLIC_STORE_NAME`.

Compose consumes `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`,
`POSTGRES_PORT`, `API_PORT`, `CUSTOMER_PORT`, `ADMIN_PORT`, `WAREHOUSE_PORT`.

No secrets are committed. `.env` is gitignored.

## Security baseline

- Spring Security stateless sessions; Argon2id password hashing
- Short-lived JWT access tokens (`iss`, `aud`, `token_type`, `ver`, `jti`) with
  server-side revocation on logout/logout-all/password change
- Rotating opaque refresh tokens (SHA-256 hash only) in `HttpOnly` cookies,
  token-family reuse detection, double-submit CSRF (`X-CSRF-Token`)
- DB-backed RBAC with endpoint-specific `@PreAuthorize` checks
- Failed-login lockout, per-account and per-IP rate limiting, trusted-proxy
  configuration for forwarded headers
- Audit logs and login activity with no passwords/tokens; generic auth errors
- CORS allow-list from `CORS_ALLOWED_ORIGINS` with credentials for portal cookies
- Security headers/CSP; no generated default Spring Security user in logs
- No hardcoded credentials; all configuration via environment variables
- Webhook signature verification is scheduled for the payments phase

## Phase 5.1 authentication, bootstrap, and browser security

### Required auth configuration

Copy `.env.example` to `.env` (gitignored) and set at minimum:
`DB_URL`/`DB_USERNAME`/`DB_PASSWORD`, `JWT_SECRET` (>= 32 random bytes, from a
secret manager in production), `CORS_ALLOWED_ORIGINS` (exact portal origins),
`JWT_ISSUER`, `JWT_AUDIENCE`, `JWT_ACCESS_TTL_SECONDS` (default 900),
`JWT_REFRESH_TTL_SECONDS` (default 604800), `AUTH_REFRESH_COOKIE_SECURE`,
`AUTH_REFRESH_COOKIE_SAME_SITE`, `AUTH_TRUST_FORWARDED_HEADERS`,
`AUTH_TRUSTED_PROXY_IPS`, `AUTH_LOGIN_RATE_LIMIT_PER_MINUTE`, and
`AUTH_REFRESH_RATE_LIMIT_PER_MINUTE`. No default secret or administrator
credentials are compiled into the application.

### One-time SUPER_ADMIN bootstrap

No public endpoint can create a SUPER_ADMIN. On an empty database (or any DB
with no existing SUPER_ADMIN):

```bash
export BOOTSTRAP_ADMIN_EMAIL="admin@example.com"
export BOOTSTRAP_ADMIN_PASSWORD="<strong 12+ char password>"
make dev-backend
```

Bootstrap runs transactionally at startup only when no SUPER_ADMIN exists;
it refuses to promote an existing email, sets `must_change_password=true`, and
writes an `AUTH_SUPER_ADMIN_BOOTSTRAP` audit entry. Log in with those
credentials, immediately call `POST /api/v1/auth/change-password` (with the
refresh cookie and `X-CSRF-Token`), then remove the bootstrap env vars. Until
the password is changed, all endpoints except `/api/v1/auth/me`, `/logout`, and
`/change-password` return `403`.

### Browser cookie / CSRF strategy

- `POST /api/v1/auth/login` (or `/register`) returns a short-lived JWT
  `accessToken` in JSON and sets `sanvi_refresh_token` (`HttpOnly`, `Secure`
  in production, `Path=/api/v1/auth`, `SameSite=Lax|Strict`) plus a readable
  `sanvi_csrf_token` cookie.
- Portals must keep the access token **in memory only** (never
  `localStorage`/`sessionStorage`) and send it as `Authorization: Bearer`.
- State-changing cookie-auth requests (`/refresh`, `/logout` with refresh
  cookie, `/logout-all`, `/change-password`) must send
  `X-CSRF-Token` equal to the `sanvi_csrf_token` cookie value and use
  `credentials: 'include'`.
- Refresh tokens rotate on every `/refresh`; reuse of a revoked token revokes
  the whole token family. Logout, logout-all, and password change revoke
  access tokens (JTI denylist + `token_version`) and refresh tokens.
- The demo portals keep the access token in `localStorage` and do not refresh it.
  Bring them in line with `docs/AUTH-SECURITY.md` before production.

### Production configuration requirements

- Serve only over HTTPS/TLS with HSTS at the reverse proxy.
- Provide `JWT_SECRET` from a secret manager; set
  `AUTH_REFRESH_COOKIE_SECURE=true`, `AUTH_REFRESH_COOKIE_SAME_SITE=Strict`
  (or `Lax`), strict HTTPS `CORS_ALLOWED_ORIGINS`, and
  `AUTH_TRUST_FORWARDED_HEADERS=true` with explicit `AUTH_TRUSTED_PROXY_IPS`
  only behind a trusted proxy.
- Remove `BOOTSTRAP_ADMIN_*` env vars after bootstrap.
- Use a distributed (e.g. Redis) `RateLimitStore` for multi-instance
  deployments; the current in-memory limiter is single-instance only.
- Monitor `audit_logs` and `login_activity`; enforce portal CSP and security
  headers; see `docs/DEPLOYMENT.md` for the full checklist.

### Authentication docs

- `docs/API.md` — auth endpoints, cookies, CSRF, RBAC
- `docs/AUTH-SECURITY.md` — browser auth/CSRF strategy, key rotation, security headers
- `docs/DEVELOPMENT.md` — safe one-time SUPER_ADMIN bootstrap procedure
- `docs/DEPLOYMENT.md` — production auth/env requirements

## Next steps (pending your approval)

Business-domain phases (catalog, cart/checkout, payments, orders, manufacturing
& inventory, warehouse fulfillment, logistics, returns, analytics) and
production readiness. See `docs/ROADMAP.md`.

## License

Internal commercial use.
