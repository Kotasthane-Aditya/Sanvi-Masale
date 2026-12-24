# Business Requirements Document (BRD) — Sanvi

**Project:** Sanvi — Single-Vendor E-commerce Platform  
**Status:** Draft for approval (Phase 2/3 planning artifact)  
**Date:** 2026-12-22  
**Scope rule:** This document defines business requirements. It does **not** authorize Phase 2+ feature implementation without explicit approval.

## 1. Executive summary

Sanvi is a single-vendor, Indian manufacturer-owned e-commerce business platform. The business owner manufactures products, owns one warehouse (initially), controls pricing/availability, sells directly to end customers, fulfills orders through its own warehouse, and uses external payment gateways and delivery partners.

The platform will be a complete business ecosystem (not a demo/cart prototype) with three independent portals, one centralized backend, and one PostgreSQL database.

## 2. Business goals

- Sell manufacturer-owned products directly to customers online.
- Provide a professional customer buying experience (browse to post-delivery).
- Centralize operations in an admin portal (catalog, inventory, orders, manufacturing oversight, payments, shipping, promotions, reports).
- Enable warehouse staff to execute fulfillment accurately and quickly.
- Maintain inventory, payment, and order integrity across the full lifecycle.
- Support configurable Indian payment and logistics integrations (sandbox/test mode during development; no real customer payments or real shipping bookings).
- Build a secure, maintainable, scalable modular monolith that can evolve by phases.

## 3. Business context

| Item | Decision |
|---|---|
| Business model | Single-vendor (NOT a marketplace) |
| Seller | One manufacturer/organization (Sanvi) |
| Inventory owner | Business owner; single warehouse initially |
| Sales channel | Direct-to-customer web storefront |
| Geography | India (INR, GST-ready) |
| Payments | External gateways (configurable; provider selection deferred) |
| Shipping | External delivery partners (configurable; provider selection deferred) |
| Manufacturing | Owner manufactures products; manufacturing module required (phased) |

## 4. Stakeholders and users

| Stakeholder | Interest |
|---|---|
| Business owner | Revenue, control, visibility, profitability, brand trust |
| Customer | Easy discovery, secure checkout, reliable delivery, returns/refunds |
| Admin/operations staff | Efficient catalog/order/payment/shipping management |
| Manufacturing staff/manager | Production planning, BOM/raw-material tracking, finished-goods stock |
| Warehouse staff | Clear pick/pack/dispatch tasks, accurate inventory |
| Support staff | Customer issue resolution, order/refund visibility |
| Delivery/payment partners | Correct API/webhook integration |

## 5. In-scope portals

### 5.1 Customer portal
Modern responsive storefront: auth/profile/addresses, catalog/search/filter, cart, checkout, payments, order tracking/history, invoices, cancellations/returns/refunds, support/policies.

### 5.2 Admin portal
Centralized operations dashboard: admin auth/RBAC/audit, analytics, product/category management, manufacturing/production, inventory oversight, order management, customer management, warehouse oversight, delivery-partner config, payment-gateway admin, marketing/promotions, reports/exports.

### 5.3 Warehouse portal
Operational fulfillment UI: warehouse auth/RBAC, dashboard queues, picking/packing/dispatch workflow, inventory movements, returns processing, employee/task tracking.

## 6. High-level business requirements

### BR-01 Customer commerce
Customers must be able to discover products, manage carts, checkout securely, pay, and track orders.

### BR-02 Admin operations
Admins must manage catalog, pricing, stock, orders, customers, promotions, and integrations from one portal.

### BR-03 Warehouse fulfillment
Warehouse users must receive confirmed orders, pick/pack/dispatch accurately, and update statuses/inventory.

### BR-04 Manufacturing
Business must record raw materials, BOM/production (phased depth), QC, and finished-goods stock updates.

### BR-05 Inventory integrity
System must maintain real-time, auditable stock (on-hand/reserved/available/damaged/returned) with safe concurrent updates.

### BR-06 Payments
Payments must be server-verified, idempotent, webhook-reconciled, and auditable. No frontend-trusted payment success.

### BR-07 Shipping
Shipments must be created/tracked through configurable delivery adapters; status updates handled via webhooks with idempotency.

### BR-08 Order lifecycle
Orders must follow controlled state transitions with full history and consistent side effects (inventory/payment/shipment).

### BR-09 Returns/refunds
Returns, inspections, refunds/replacements must be traceable and inventory-correct.

### BR-10 Security/compliance
RBAC, data isolation, secure secrets, audit logs, PII protection, and India/GST-ready records.

### BR-11 Observability & operations
Health checks, logs, metrics-ready design, migration-safe schema, backups/recovery plan.

## 7. Assumptions (approved/default where unspecified)

- Brand display name is **Sanvi** (1A: display-only rename; internal code/package IDs may remain `veda` until an explicit refactor is approved).
- Single organization, single warehouse for v1.
- Currency INR; GST-ready fields/workflows required (exact GST-inclusive/exclusive rule to be confirmed before pricing implementation).
- Full ecosystem planned; implementation is phase-by-phase with explicit approval per phase.
- Integrations: providers not selected yet; design pluggable adapters now. **No real payments/shipping bookings in development**. Sandbox/test mode only.
- Auth details (OTP/2FA) deferred; default future baseline is email+password + RBAC, extensible to OTP/2FA.
- Local environment only for now; staging/production/CI/CD details deferred.
- Manufacturing depth: v1 starts with a lighter finished-goods inward + batch model, but schema/design must extend to full BOM/raw-material/production-cost/QC.

## 8. Constraints

- Modular monolith (no premature microservices).
- Java 21 + Spring Boot backend; Next.js + React + TypeScript frontends; PostgreSQL; Flyway; Docker.
- No hardcoded secrets/credentials/URLs/prices.
- No fake payment/shipping integrations presented as production.
- Never trust frontend-supplied prices, stock, totals, or payment status.

## 9. Out of scope (Phase 1 / current approval)

- Any Phase 2+ business-feature code implementation.
- Real gateway/shipping bookings.
- Multi-vendor marketplace features.
- Native mobile apps (web responsive only).

## 10. Success criteria

- Approved BRD/SRS/ERD/architecture/roadmap.
- Phase-by-phase delivery with tests, docs, and verification per phase.
- End-to-end order flow works in sandbox/test integrations before production.
- No critical security/inventory/payment integrity defects in completed modules.
