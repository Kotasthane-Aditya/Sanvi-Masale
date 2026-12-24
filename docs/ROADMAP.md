# Roadmap — Sanvi Masale

> Current status (2026-12-24) is in [PROJECT-STATUS.md](PROJECT-STATUS.md). The tables below predate the demo work.

Status: **Phases 1, 4, 5.1, 6, 7, and 8 complete** (checkout is COD-only when enabled; online payments/inventory/delivery are later phases). Planning documents for Phases 2/3 drafted; later phases require explicit approval.

## Planning artifacts (drafted)

- `docs/BRD.md` — Business Requirements Document
- `docs/SRS.md` — Software Requirements Specification
- `docs/ROLES-PERMISSIONS.md` — roles and permissions matrix
- `docs/MODULES.md` — modular monolith module breakdown
- `docs/LIFECYCLES.md` — order/warehouse/manufacturing/payment/shipment lifecycles
- `docs/INTEGRATION-ARCHITECTURE.md` — payment/delivery adapter + webhook architecture
- `docs/ERD.md` — planned database entity relationship design
- `docs/ARCHITECTURE.md` — system architecture baseline
- `docs/REQUIREMENTS.md` — Phase 1 requirements summary

## Phase plan

| Phase | Focus | Status |
|-------|-------|--------|
| 1 | Requirements analysis & foundation (environment, structure, portals, backend, DB, Flyway, Swagger, health, Docker, docs, verification) | Complete |
| 2 | System architecture & technology selection | Draft docs complete; implementation not started |
| 3 | Database schema & ER diagrams | Draft ERD; Flyway migrations V1-V8 applied |
| 4 | Project structure & development environment | Complete |
| 5 | Authentication & authorization | Complete (Phase 5.1 hardening) |
| 6 | Product & category management | Complete |
| 7 | Customer storefront | Complete (read-only catalog browse) |
| 8 | Cart & checkout | Complete (server-side cart, COD checkout, immutable orders) |
| 9 | Payment integration | Not started (sandbox only when approved) |
| 10 | Order management | Not started |
| 11 | Manufacturing & inventory management | Not started |
| 12 | Warehouse portal | Not started |
| 13 | Delivery partner integrations | Not started (sandbox only when approved) |
| 14 | Returns, refunds, customer support | Not started |
| 15 | Admin analytics & reports | Not started |
| 16 | Testing & security audit | Partial (backend health test + portal builds/typecheck) |
| 17 | Docker deployment & CI/CD | Compose configured; CI/CD not started |
| 18 | Production readiness | Checklist drafted in `docs/DEPLOYMENT.md` |

## Phase gate

Phases 5.1, 6, 7 and 8 have been implemented and verified locally. Next recommended step: Phase 9 payment integration (sandbox only when approved), then Phase 10 order management and Phase 11 manufacturing/inventory.

| Phase | Focus | Status |
|-------|-------|--------|
| 1 | Requirements analysis & foundation (environment, structure, portals, backend, DB, Flyway, Swagger, health, Docker, docs, verification) | Complete |
| 2 | System architecture & technology selection | Documented; no implementation started |
| 3 | Database schema & ER diagrams | Draft ERD; Flyway migrations V1-V8 applied |
| 4 | Project structure & development environment | Complete |
| 5 | Authentication & authorization | Complete (Phase 5.1) |
| 6 | Product & category management | Complete |
| 7 | Customer storefront | Complete (read-only catalog browse) |
| 8 | Cart & checkout | Complete (server-side cart, COD checkout, immutable orders) |
| 9 | Payment integration | Not started |
| 10 | Order management | Not started |
| 11 | Manufacturing & inventory management | Not started |
| 12 | Warehouse portal | Not started |
| 13 | Delivery partner integrations | Not started |
| 14 | Returns, refunds, customer support | Not started |
| 15 | Admin analytics & reports | Not started |
| 16 | Testing & security audit | Partial (backend health test + portal builds/typecheck) |
| 17 | Docker deployment & CI/CD | Compose configured; CI/CD not started |
| 18 | Production readiness | Checklist drafted in docs/DEPLOYMENT.md |

## Phase 2 gate

Do not start Phase 2 implementation without explicit approval. The Phase 1
completion report (`docs/PHASE-1-REPORT.md`) contains the full evidence base
for the gate review.
