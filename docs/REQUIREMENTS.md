# Requirements summary — Sanvi Masale (Phase 1 planning evidence)

This document summarizes the business and software requirements analyzed before
Phase 1 implementation. It supports the Phase 1 deliverable and is not a
substitute for the full BRD/SRS, which should be ratified before Phase 2.

## Business context

Single-vendor, Indian manufacturer-owned e-commerce business:

- One business owner manufactures products independently.
- One owned warehouse manages inventory and fulfillment.
- Products sold directly to end customers through one storefront.
- External delivery partners and payment gateways are used for shipping and
  transactions (integrations configured later, sandbox mode during development).
- Not a multi-vendor marketplace.

## Portals

1. Customer portal — storefront, cart, checkout, orders, profile, support.
2. Admin portal — centralized operations: catalog, inventory, orders, customers,
   payments administration, delivery partners, marketing, reports.
3. Warehouse portal — receiving, picking, packing, dispatch, inventory, returns.

## Functional requirements (Phase 1 scope only)

- Centralized REST API with health endpoint, OpenAPI docs, Flyway migrations,
  Spring Security baseline, CORS configuration.
- Three independently deployable Next.js portals sharing one API and database.
- Environment-based configuration; no committed secrets.
- Docker Compose for API, database, and portals.
- Observability: health endpoint reporting API/database/migration state.

Deferred (later phases): authentication, catalog, cart/checkout, payments,
orders, inventory, manufacturing, warehouse fulfillment, logistics integrations,
returns/refunds, notifications, reports, analytics.

## Non-functional requirements

- Clean architecture, SOLID, layered backend (controllers/services/repositories).
- TypeScript strict mode; Java 21; pinned dependency versions.
- PostgreSQL with Flyway; transactions for payments/orders/inventory.
- Secure-by-default API; problem-detail errors without stack traces.
- Performance: pagination, indexes, lazy loading, caching (planned).
- Testing: JUnit backend tests; frontend/E2E planned.
- Documentation: OpenAPI, architecture, database, deployment.

## User roles and permissions matrix (planned; enforced later)

| Capability | Customer | Admin | Warehouse |
|------------|----------|-------|-----------|
| Browse products | Yes | Yes | No |
| Place orders | Yes | Yes (override) | No |
| Manage catalog | No | Yes | No |
| Manage inventory | No | Yes (oversight) | Yes (execution) |
| Pick/pack/dispatch | No | No | Yes |
| Configure payments/shipping | No | Yes | No |
| View reports | No | Yes | No |

## Assumptions and open questions

- Brand name `Sanvi Masale`; configurable via `NEXT_PUBLIC_STORE_NAME`.
- Currency INR; tax/GST rules to be configured in a later phase.
- Delivery partners and payment gateways to be selected/configured in later
  phases; sandbox/test mode only during development.
- Warehouse locations, bins/racks, and employee model to be defined in the
  warehouse phase.
- No real customer payments or real shipping bookings during development.
