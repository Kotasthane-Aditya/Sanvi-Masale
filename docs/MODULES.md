# Module Breakdown — Sanvi (Modular Monolith)

**Status:** Draft for approval (Phase 2/3 planning artifact)

## Architecture style

- **Modular monolith**: one deployable backend, clear internal domain modules, shared database with owned tables per domain.
- No microservices until a proven scaling/team boundary requires it.
- Future extractable seams: payments, shipping, notifications, reporting.

## Backend modules (planned packages under `com.veda.store`)

> Note: internal package name remains `com.veda.store` under 1A brand-only rename; a full refactor to `com.sanvi.*` requires explicit approval.

| Module | Responsibility | Key components (future) |
|---|---|---|
| `common` | Shared primitives | errors, pagination, audit, idempotency, clock, money, enums, base entities |
| `config` | App/security/docs config | security, CORS, OpenAPI, Jackson, async, cache, storage |
| `auth` | Identity & sessions | users, roles, permissions, tokens, password reset, OTP extension point |
| `customer` | Customer profiles | profile, addresses, preferences |
| `catalog` | Product master data | categories, products, variants, images, SKUs, attributes |
| `pricing` | Price/promo logic | price rules, coupons, discounts, tax calculation service |
| `cart` | Shopping cart | cart, cart items, cart validation |
| `checkout` | Checkout orchestration | address/serviceability, totals snapshot, order creation command |
| `order` | Order lifecycle | orders, order items, status history, state machine |
| `payment` | Payment domain | transactions, refunds, gateway adapters, webhook handlers |
| `inventory` | Stock ledger | warehouses/locations, inventory balances, movements, reservations |
| `manufacturing` | Production domain | raw materials, BOM, production orders, batches, QC |
| `warehouse` | Fulfillment ops | pick/pack/dispatch tasks, return receiving |
| `shipping` | Logistics domain | shipments, partners, labels/AWB, tracking webhooks, adapters |
| `returns` | Returns/refunds workflow | return requests/items, inspection, disposition, refund triggers |
| `notification` | Messaging | email/SMS/WhatsApp templates, dispatch, delivery logs |
| `reporting` | Analytics/exports | sales/order/inventory/payment/tax reports, CSV/Excel export |
| `admin` | Admin operations | dashboard aggregates, config, user management |
| `storage` | File/object storage | product images, invoices, documents (S3-compatible adapter) |

## Frontend modules (per portal)

Each portal remains independently deployable (`apps/customer-portal`, `apps/admin-portal`, `apps/warehouse-portal`).

Common internal structure (planned):
- `app/` — routes/layouts/pages
- `components/` — reusable UI components
- `features/` — domain feature modules (auth, catalog, cart, orders etc.)
- `lib/` — API client, config, auth helpers, formatting
- `types/` — shared DTO/types
- `tests/` — component/e2e tests

## Cross-cutting rules

- Controllers: HTTP mapping/validation only.
- Services: business rules, transactions, orchestration.
- Repositories: persistence only.
- DTOs: API contracts; never expose entities directly.
- Integrations: interface + provider adapter + webhook verifier + retry/idempotency.
- Domain events (internal): used for side effects (notifications, audit, projections) without tight coupling.
