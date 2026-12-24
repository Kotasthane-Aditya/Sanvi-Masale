# Deployment — Sanvi Masale (Phase 5.1)

## Docker Compose

```bash
cp .env.example .env
# set POSTGRES_PASSWORD, DB_PASSWORD, JWT_SECRET, CORS_ALLOWED_ORIGINS, NEXT_PUBLIC_STORE_NAME
make docker-config   # validates compose.yml without a daemon
make docker-up       # builds and starts postgres, api, customer-portal,
                     # admin-portal, warehouse-portal
make docker-down
```

Compose services:

| Service | Image/Build | Port | Depends on |
|---------|-------------|------|------------|
| postgres | postgres:16.16-alpine | 5432 | — |
| api | backend/Dockerfile | 8080 | postgres healthy |
| customer-portal | apps/customer-portal/Dockerfile | 3000 | api healthy |
| admin-portal | apps/admin-portal/Dockerfile | 3001 | api healthy |
| warehouse-portal | apps/warehouse-portal/Dockerfile | 3002 | api healthy |

Health checks:
- postgres: `pg_isready`
- api: `wget -q -O /dev/null http://localhost:8080/api/v1/health`

Frontend images use Next.js standalone output (`node .next/standalone/server.js`)
with `NEXT_PUBLIC_API_URL` and `NEXT_PUBLIC_STORE_NAME` passed as build args.
The API image runs as a non-root `app` user on Temurin JRE Alpine.

## Docker status (this environment)

The Docker daemon was unavailable in this sandbox, so Docker images were not
built or run through Compose. `docker-compose.yml` was validated with
`docker-compose config` (Docker Compose CLI v5.8.1) and is syntactically
correct. All services were verified natively:

- API on port 8080
- PostgreSQL 16 on port 5434 (local cluster for verification)
- Portals on ports 3000, 3011, 3012 (3001/3002 occupied by unrelated
  processes in this sandbox)

## Production checklist (Phase 5.1)

- [x] Authentication/RBAC implemented (`/api/v1/auth/*`, `/api/v1/admin/users`)
  with Argon2id, JWT access tokens, rotating HttpOnly refresh cookies, CSRF,
  lockout, rate limiting, and audit logging.
- [ ] Secrets: never commit `.env`; use a secret manager or encrypted CI
  variables for `POSTGRES_PASSWORD`, `DB_PASSWORD`, `JWT_SECRET`, gateway credentials.
- [ ] TLS termination (reverse proxy/Nginx or managed load balancer).
- [ ] Restrict `CORS_ALLOWED_ORIGINS` to exact production origins.
- [ ] Strong database password; non-root DB user with least privileges.
- [ ] Database backups and point-in-time recovery.
- [ ] Run Flyway migrations before API startup; `clean-disabled: true`.
- [ ] Resource limits (CPU/memory) in Compose/Kubernetes.
- [ ] Health checks and uptime monitoring.
- [ ] Structured logging without PII/secrets; log aggregation.
- [ ] Container image scanning and pinned base images (already pinned).
- [ ] Non-root container users (API and portals already run as non-root).
- [ ] Auth env: set `JWT_SECRET` (>= 32 random bytes), `JWT_ISSUER`, `JWT_AUDIENCE`,
  `AUTH_TRUST_FORWARDED_HEADERS=true` only behind a configured trusted proxy,
  `AUTH_REFRESH_COOKIE_SECURE=true` over HTTPS,
  `AUTH_REFRESH_COOKIE_SAME_SITE=Strict|Lax`, and strict `CORS_ALLOWED_ORIGINS`.
- [ ] Do not set `BOOTSTRAP_ADMIN_PASSWORD` in persistent deployment config. Use it only
  for one-time bootstrap when no SUPER_ADMIN exists, then rotate admin password and
  remove the env var.
- [ ] Signing key rotation: rotate `JWT_SECRET` during a maintenance window (invalidates
  active access tokens) and store in a secret manager. Future enhancement: `kid`-based
  multi-key validation.
- [ ] Replace in-process login/refresh rate limiting with a distributed limiter (Redis)
  for multi-instance deployments.
- [ ] Browser auth/CSRF: keep access token in memory only; rely on `HttpOnly; Secure`
  refresh cookie and double-submit `X-CSRF-Token`; enforce CSP and security headers at
  edge/portals; never place JWTs in localStorage.
- [ ] Monitor `audit_logs` and `login_activity` for failed logins, token reuse, and role
  assignment/bootstrap events.
- [ ] Payment/webhook signature verification; sandbox credentials only.
