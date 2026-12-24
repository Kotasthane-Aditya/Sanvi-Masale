# Authentication & Browser Security (Phase 5.1)

## Token model

- **Access token**: short-lived JWT (default 15 min, `JWT_ACCESS_TTL_SECONDS`), signed with HMAC key derived from `JWT_SECRET` (>= 32 bytes). Claims: `sub`, `jti`, `iss`, `aud`, `exp`, `iat`, `roles`, `ver`, `token_type=access`.
  - Held **in memory only** in browser portals (never in `localStorage`/`sessionStorage`).
  - Sent as `Authorization: Bearer <token>`.
- **Refresh token**: opaque 512-bit random value; only its SHA-256 hash is stored in `refresh_tokens`.
  - Delivered as `HttpOnly` cookie `sanvi_refresh_token` with `Path=/api/v1/auth`, `Secure` when `AUTH_REFRESH_COOKIE_SECURE=true`, `SameSite=Lax|Strict` via `AUTH_REFRESH_COOKIE_SAME_SITE`.
  - Rotated on every `/api/v1/auth/refresh`; old token is revoked. Reuse of a revoked token revokes the entire token family.
  - Expiry controlled by `JWT_REFRESH_TTL_SECONDS` (default 7 days).

## CSRF protection (double-submit token)

Spring Security CSRF is disabled for stateless bearer endpoints. Cookie-authenticated state-changing requests use a double-submit token:

1. On `register`/`login`, the API sets a readable cookie `sanvi_csrf_token` (`Path=/`, same `Secure`/`SameSite` settings as refresh cookie).
2. For `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout` (when refresh cookie present), `POST /api/v1/auth/logout-all`, `POST /api/v1/auth/change-password`, the portal sends `X-CSRF-Token: <sanvi_csrf_token value>`.
3. The backend requires the header to equal the cookie; otherwise returns `403`.
4. On logout/change-password both cookies are cleared.

Because `SameSite=Lax/Strict` plus `X-CSRF-Token` are required, cross-site form posts cannot refresh or mutate sessions.

## Recommended portal flow (customer 3000, admin 3001, warehouse 3002)

1. `POST /api/v1/auth/login` with `credentials: 'include'`; store only `accessToken` in a module-level variable (in memory).
2. Refresh proactively before access-token expiry via `POST /api/v1/auth/refresh` with `credentials: 'include'` and `X-CSRF-Token` header; replace in-memory access token.
3. On `401`, attempt one refresh then retry; if refresh fails, clear in-memory token and redirect to login.
4. Call `POST /api/v1/auth/logout` / `logout-all` with `X-CSRF-Token` on sign-out; clear in-memory token.
5. Never trust client-side role claims for authorization decisions; UI may use `/api/v1/auth/me` for display only. Backend enforces RBAC via `@PreAuthorize`.

## CORS, headers, CSP

- `CORS_ALLOWED_ORIGINS` must list exact comma-separated portal origins (`http://localhost:3000,http://localhost:3001,http://localhost:3002` locally; HTTPS origins in production). `allowCredentials=true` is required for HttpOnly refresh cookies; allowed headers include `X-CSRF-Token`.
- API adds `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy`, and `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'` (JSON API only). Portals must set their own CSP allowing only their Next.js assets/connect origins; add HSTS at the TLS-terminating edge.

## Signing-key rotation

- `JWT_SECRET` is loaded from environment/secret manager; never hardcoded.
- Rotating `JWT_SECRET` invalidates outstanding access tokens (short TTL limits impact) and requires coordinated rollout.
- Future enhancement: `kid`-based multi-key validation for zero-downtime rotation.

## SUPER_ADMIN bootstrap

See `docs/DEVELOPMENT.md` and `docs/DEPLOYMENT.md`. Bootstrap is env/secret-driven, one-time, transactional, audited, refuses to auto-promote existing accounts, and sets `must_change_password=true` so the admin must rotate the initial password before accessing other endpoints.
