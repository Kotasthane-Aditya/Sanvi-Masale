# API — Sanvi Masale (Phase 8)

## Base URL

Local: `http://localhost:8080`
Docker: `http://localhost:8080` (published API port)

## Versioning

API paths are versioned as `/api/v1/...`. Breaking changes introduce `/api/v2/`.
OpenAPI document: `GET /v3/api-docs`; Swagger UI: `GET /swagger-ui.html`.

## Phase 1 endpoints

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| GET | `/api/v1/health` | public | API, database, Flyway health |
| GET | `/v3/api-docs` | public | OpenAPI 3.1 JSON |
| GET | `/swagger-ui.html` | public | Swagger UI |
| GET | `/actuator/health` | public | Actuator health |

## Phase 5/5.1 authentication endpoints

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/api/v1/auth/register` | public | Register customer account (assigns `CUSTOMER` role) |
| POST | `/api/v1/auth/login` | public | Login with email/password; returns access token + sets refresh/CSRF cookies |
| POST | `/api/v1/auth/refresh` | refresh cookie + CSRF header | Rotate refresh token and issue new access token |
| POST | `/api/v1/auth/logout` | refresh cookie + CSRF header (and/or Bearer) | Revoke presented refresh token and current access token context |
| POST | `/api/v1/auth/logout-all` | Bearer + CSRF header | Revoke all active refresh tokens and bump token version |
| GET | `/api/v1/auth/me` | Bearer | Current user profile/roles |
| POST | `/api/v1/auth/change-password` | Bearer + CSRF header | Change password; revokes refresh tokens and invalidates access tokens |
| GET | `/api/v1/admin/users` | Bearer + `SUPER_ADMIN` + `user:manage` | List users (admin) |
| POST | `/api/v1/admin/users/{userId}/roles?role=ROLE_CODE` | Bearer + `SUPER_ADMIN` + `user:manage` | Assign role to user (admin) |

Auth notes:
- Access token: short-lived JWT Bearer (`Authorization: Bearer <token>`). Contains issuer, audience, token type, and token version.
- Refresh token: opaque random token set as `HttpOnly` cookie (`sanvi_refresh_token`, path `/api/v1/auth`); only SHA-256 hash stored in DB; rotated on refresh; reuse detection revokes token family.
- CSRF: double-submit token. Server sets readable `sanvi_csrf_token` cookie; state-changing cookie-auth requests (`refresh`, `logout` when cookie present, `logout-all`, `change-password`) must send `X-CSRF-Token` header with matching value.
- Access-token invalidation: logout/logout-all/password change revoke access token JTI and bump user token version; old access tokens are rejected by server-side checks.
- Registration always creates a `CUSTOMER` user and returns a generic conflict message on duplicate registration.
- Login/lockout responses are generic to reduce account enumeration.
- No public admin-creation endpoint. First SUPER_ADMIN is created only by controlled bootstrap when no SUPER_ADMIN exists (see DEVELOPMENT/DEPLOYMENT docs).

## Health response example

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

Database `DOWN` makes the endpoint return HTTP `503 SERVICE_UNAVAILABLE`.

## Error format

Errors use Spring's `ProblemDetail` (RFC 7807):

```json
{
  "type": "about:blank",
  "title": "Internal Server Error",
  "status": 500,
  "detail": "An unexpected error occurred.",
  "instance": "/api/v1/health"
}
```

Validation failures:

```json
{
  "title": "Validation Failed",
  "status": 400,
  "detail": "One or more validation fields are invalid.",
  "errors": { "email": "must be a well-formed email address" }
}
```

Stack traces and internal messages are never included in responses.

## Planned API conventions (later phases)

- Pagination: `page` (0-based) and `size`, defaults 20, max 100.
- Timestamps: ISO-8601 UTC.
- Money: decimal strings/numbers, currency implied INR for the Indian business.
- Idempotency: `Idempotency-Key` header for payment/shipment webhooks.
- Ordering, filtering, and search via query parameters; consistent `sort` fields.
- API authentication: Bearer JWT (or secure sessions) with RBAC; admin APIs never
  exposed to customer portals.

## Cart endpoints (Phase 8)

Authenticated `CUSTOMER` only (`Authorization: Bearer <access token>`). All prices and totals are recomputed server-side from active catalog data.

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/v1/cart` | Active cart with items, availability flags, item count and GST-inclusive subtotal |
| POST | `/api/v1/cart/items` | Add `{variantId, quantity}` (1–99); increments existing line, refreshes price snapshot |
| PATCH | `/api/v1/cart/items/{itemId}` | Update `{quantity}` and refresh price snapshot |
| DELETE | `/api/v1/cart/items/{itemId}` | Remove one cart line |
| DELETE | `/api/v1/cart` | Clear cart |

Cart rules:
- Only ACTIVE variant/product/category in INR can be added or updated; inactive/deleted items remain visible with `available=false` so customers can remove them.
- Quantity per line capped at 99; `unit_price_snapshot` is refreshed from the current active variant selling price on add/update.
- Public catalog hides products with no ACTIVE variants (FR-CAT-04).

## Checkout and order endpoints (Phase 8)

Authenticated `CUSTOMER` only. No online payment gateway is integrated; cash on delivery is opt-in via `CHECKOUT_COD_ENABLED=true` (default `false`). Shipping fees are configurable via `CHECKOUT_FLAT_SHIPPING_FEE` (default `99.00`) and `CHECKOUT_FREE_SHIPPING_THRESHOLD` (default `1999.00`).

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/v1/checkout/options` | Currency, shipping methods, shipping fee/threshold, enabled payment methods |
| GET | `/api/v1/addresses` | Current customer's saved addresses |
| POST | `/api/v1/addresses` | Create address `{label, fullName, phone, line1, line2?, city, state, postalCode, isDefault?}` (6-digit Indian PIN) |
| DELETE | `/api/v1/addresses/{addressId}` | Delete own address |
| POST | `/api/v1/checkout` | Place immutable order; requires `Idempotency-Key` header (8–100 chars) and body `{addressId, shippingMethod:"STANDARD", paymentMethod:"COD"}` |
| GET | `/api/v1/orders` | Own orders, newest first |
| GET | `/api/v1/orders/{orderNumber}` | Own order detail with item snapshots and status history |

Checkout rules:
- Server recomputes every line from ACTIVE catalog variant/product/category; stale or unavailable cart lines fail checkout with `400`.
- `subtotal` is MRP total, `discountTotal` is MRP − selling price, `taxTotal` is included GST, `shippingTotal` is `0.00` at or above the free-shipping threshold, and `grandTotal = (subtotal − discountTotal) + shippingTotal` (INR, 2 decimals).
- Shipping address, line items (SKU/name/title/price/tax/HSN), totals, and `order_status_history` are immutable snapshots enforced by PostgreSQL triggers. Cart status becomes `CONVERTED`.
- Replaying the same `Idempotency-Key` as the same customer returns the original order (`201`); reusing a key as another customer returns `409`.
- Audit event `ORDER_PLACED` records order number, grand total, currency and payment method (no secrets or PII).

## Catalog endpoints (Phase 6)

Public (no auth):
- `GET /api/v1/catalog/categories` — active category tree
- `GET /api/v1/catalog/categories/{id}` — active category
- `GET /api/v1/catalog/products?categoryId=&q=&minPrice=&maxPrice=&page=&size=&sort=newest|oldest|name_asc`
- `GET /api/v1/catalog/products/{idOrSlug}` — active product with active variants/images and computed pricing breakdown

Admin (SUPER_ADMIN / ADMIN_OPS + catalog permissions; CSRF not required for bearer-only calls, normal auth rules apply):
- `GET/POST /api/v1/admin/catalog/categories`
- `GET/PUT/PATCH/DELETE /api/v1/admin/catalog/categories/{id}` (`PATCH .../status` requires `catalog:publish`)
- `GET/POST /api/v1/admin/catalog/products`
- `GET/PUT/PATCH/DELETE /api/v1/admin/catalog/products/{id}`
- `POST /api/v1/admin/catalog/products/{productId}/variants`
- `PUT/PATCH/DELETE /api/v1/admin/catalog/variants/{variantId}`
- `POST /api/v1/admin/catalog/products/{productId}/images` (HTTPS public URL validation)
- `DELETE /api/v1/admin/catalog/images/{imageId}`

Catalog rules:
- GST-inclusive pricing default (`gstInclusive=true`); price breakdown returns MRP, selling price, discount, taxable value, GST amount, GST rate/HSN.
- HSN required when GST rate > 0. `sellingPrice <= mrp`, positive prices, INR only.
- Product cannot be activated unless at least one ACTIVE variant exists.
- Public catalog exposes only ACTIVE categories/products/variants; drafts/inactive/archived are admin-only.
- Slugs/SKUs validated and unique among non-deleted records; updates use optimistic `version`.

## Implemented security controls (Phase 5.1)

- Password hashing: Argon2id.
- Authentication: short-lived JWT access tokens + rotating opaque refresh tokens
  (SHA-256 hash only) with token-family reuse detection and server-side access
  revocation.
- Authorization: DB-backed RBAC (`CUSTOMER`, `SUPER_ADMIN`, `ADMIN_OPS`,
  `MANUFACTURING_MANAGER`, `WAREHOUSE_MANAGER`, `WAREHOUSE_ASSOCIATE`,
  `SUPPORT_AGENT`) with endpoint-specific `@PreAuthorize` checks.
- CSRF: double-submit `X-CSRF-Token` for cookie-authenticated endpoints;
  CORS allow-list from `CORS_ALLOWED_ORIGINS` with credentials.
- Rate limiting: per-account and per-IP login/register limits, per-IP refresh
  limit, and failed-login account lockout; forwarded headers honored only from
  configured trusted proxies.
- Secrets management via environment variables / secret store; no committed
  credentials.
- Planned for later phases: webhook signature verification for payments and
  logistics, distributed rate limiting, `kid`-based JWT key rotation.
