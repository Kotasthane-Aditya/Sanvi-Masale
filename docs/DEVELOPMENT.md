# Development — Sanvi Masale (Phase 5.1)

## Prerequisites

- Java 21 (JDK)
- Maven 3.9+ (the Maven wrapper is included in `backend/`)
- Node.js 22+ LTS or 26 LTS (this environment used Node 26.15.1)
- PostgreSQL 16 (local or via Docker Compose)
- Docker Compose (optional; daemon unavailable in this sandbox)

## Setup

```bash
# root
cp .env.example .env
# edit .env: database credentials, CORS origins, store name, JWT_SECRET (>= 32 random bytes), ports

# each portal
cp apps/customer-portal/.env.example apps/customer-portal/.env
cp apps/admin-portal/.env.example apps/admin-portal/.env
cp apps/warehouse-portal/.env.example apps/warehouse-portal/.env
# edit each .env (API URL, internal API URL, store name)
```

Never edit real credentials into `.env.example`; `.env` is gitignored.

## Commands (run from repository root)

| Target | Meaning |
|--------|---------|
| `make install` | `npm ci` in each portal; `dependency:go-offline` for backend |
| `make build` | build all portals + `./mvnw clean package` for backend |
| `make typecheck` | `tsc --noEmit` in each portal |
| `make test` | backend tests (requires `.env` DB config) |
| `make dev-backend` | Spring Boot on port 8080 |
| `make dev-customer` | customer portal on port 3000 |
| `make dev-admin` | admin portal on port 3001 |
| `make dev-warehouse` | warehouse portal on port 3002 |
| `make docker-config` | validate `docker-compose.yml` (no daemon) |
| `make docker-up` / `make docker-down` | Compose stack |
| `make clean` | remove `target/` and `.next/` |

Backend commands run from `backend/` can also be invoked directly:

```bash
cd backend && ./mvnw -B test
cd backend && ./mvnw -B spring-boot:run
```

## Port map

| Service | Local port | Docker published port |
|---------|------------|-----------------------|
| API | 8080 | 8080 |
| Customer portal | 3000 | 3000 |
| Admin portal | 3001 | 3001 |
| Warehouse portal | 3002 | 3002 |
| PostgreSQL | 5432 (local) | 5432 (Compose) |

## Testing

Backend tests use JUnit 6 with the real PostgreSQL database configured through
`.env`. Frontend verification is build + typecheck; component/E2E tests are
scheduled for Phase 16.

```bash
make test           # backend
make typecheck      # all portals
make build          # all portals + backend
```

## Docker

Each service has a `Dockerfile` and a multi-stage build. Compose builds API,
PostgreSQL, and all three portals. The Docker daemon was unavailable in this
sandbox, so images were not built via Compose; `docker-compose config` was
validated successfully (`make docker-config`).

## Phase 5.1 auth hardening notes

- Auth endpoints are available under `/api/v1/auth/*` (register/login/refresh/logout/me/change-password).
- Refresh token is stored in an HttpOnly cookie (`sanvi_refresh_token`) and rotated on refresh.
- State-changing cookie-auth requests require `X-CSRF-Token` header matching `sanvi_csrf_token` cookie.
- Access tokens are short-lived JWTs and are server-invalidated on logout/logout-all/password change via token version/JTI revocation.
- Login/register and refresh requests are rate-limited per account/IP; `X-Forwarded-For` is honored only when `AUTH_TRUST_FORWARDED_HEADERS=true` and the peer is in `AUTH_TRUSTED_PROXY_IPS`.

### First SUPER_ADMIN bootstrap (safe, one-time)

No public endpoint can create/admin-promote SUPER_ADMIN.

1. Ensure no SUPER_ADMIN exists.
2. Set env vars (do not commit real values):
   - `BOOTSTRAP_ADMIN_EMAIL=<admin email>`
   - `BOOTSTRAP_ADMIN_PASSWORD=<strong password (min 12 chars)>`
3. Start backend once. Bootstrap runs transactionally on startup:
   - creates SUPER_ADMIN only when no SUPER_ADMIN exists
   - refuses if email already exists
   - sets `must_change_password=true`
   - writes `AUTH_SUPER_ADMIN_BOOTSTRAP` audit log
4. Login as bootstrap admin, then immediately call change-password endpoint.
5. Remove bootstrap password env var after successful bootstrap.

### Known limitations (current)

- No forgot-password/reset-email flow.
- Rate limiting is in-process (single instance). Production should use a distributed limiter (Redis) behind trusted proxies.
- Access-token denylist is stored in DB (`revoked_access_tokens`) for invalidation; cleanup job/scheduler can be added for expired rows.
- Browser portal UI/auth integration is not implemented yet (API-side controls are ready).

## Troubleshooting

- `next start` warns it does not work with `output: standalone`. Local
  verification used `next start` successfully; Docker images use
  `node .next/standalone/server.js`.
- If ports 3001/3002 are occupied, run portals with `PORT=3011`/`PORT=3012`
  (Compose still maps 3001/3002).
- Backend tests need `DB_URL`/`DB_USERNAME`/`DB_PASSWORD` and `JWT_SECRET` in the
  environment; source `.env` before `make test` or `./mvnw test`.
- Spring Boot 4.2 requires `spring-boot-starter-flyway` for Flyway auto
  configuration; it is declared in `backend/pom.xml`.
- `NEXT_PUBLIC_*` variables are inlined at build time; set them before
  `npm run build` or in the app `.env` for dev.

## Code conventions

- TypeScript strict mode; `tsc --noEmit` must pass.
- Java 21; records for DTOs/responses; constructor injection.
- No comments unless required; no TODOs or placeholder implementations in
  completed modules.
- No hardcoded credentials, URLs, prices, or business-specific configuration.
- Environment variables for all configuration.
