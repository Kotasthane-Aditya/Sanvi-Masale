# Software Requirements Specification (SRS) — Sanvi Masale

**Status:** Draft for approval (Phase 2/3 planning artifact)  
**Date:** 2026-12-22

## 1. Introduction

### 1.1 Purpose
Define functional and non-functional software requirements for the Sanvi Masale single-vendor e-commerce platform.

### 1.2 Scope
Three portals (Customer, Admin, Warehouse), one centralized Spring Boot modular-monolith backend, one PostgreSQL database, external payment/logistics/notification integrations via adapters.

### 1.3 Definitions
- **RBAC:** Role-based access control.
- **BOM:** Bill of Materials.
- **RTO:** Return to Origin.
- **Idempotency:** Repeating the same operation/request does not create duplicate side effects.

## 2. Overall description

### 2.1 Product perspective
A web platform with separate portal UIs sharing one backend API and one database. Backend enforces all business rules, authorization, pricing/totals, stock, and payment/shipment state.

### 2.2 User classes
Customer, Super Admin, Admin/Ops, Manufacturing Manager, Warehouse Manager, Warehouse Associate, Support Agent (optional). See `docs/ROLES-PERMISSIONS.md`.

### 2.3 Operating environment
- Web browsers (desktop/mobile/tablet).
- Local dev: Node.js, Java 21, PostgreSQL, Docker Compose.
- Future prod: containerized services behind TLS reverse proxy.

### 2.4 Design constraints
Modular monolith; REST APIs; Flyway migrations; no secrets in code; sandbox-only external integrations during development.

## 3. Functional requirements

### 3.1 Authentication and authorization
- FR-AUTH-01: System shall support registration/login/logout for customers and staff.
- FR-AUTH-02: System shall support email/password authentication; design shall be extensible to mobile OTP.
- FR-AUTH-03: System shall hash passwords with BCrypt or Argon2.
- FR-AUTH-04: System shall enforce RBAC and resource-level authorization server-side.
- FR-AUTH-05: System shall support password reset/forgot-password flows.
- FR-AUTH-06: System shall record admin/staff login/activity/audit events.
- FR-AUTH-07: System shall support session/JWT strategy with secure refresh-token handling (decision at Phase 5).
- FR-AUTH-08: System shall lock/rate-limit abusive auth attempts.

### 3.2 Customer profile
- FR-CUST-01: Customer shall manage profile and multiple addresses.
- FR-CUST-02: System shall validate address fields and serviceability (when shipping integration active).

### 3.3 Catalog
- FR-CAT-01: Admin shall CRUD categories/subcategories/products/variants/images/SKUs.
- FR-CAT-02: System shall store MRP, selling price, discount, GST classification, specifications, status.
- FR-CAT-03: System shall support product search, filters, sort, pagination.
- FR-CAT-04: System shall expose only active/available products to customers.
- FR-CAT-05: System shall support bulk import/export (later phase; format defined before implementation).

### 3.4 Cart and checkout
- FR-CART-01: Customer shall add/update/remove cart items.
- FR-CART-02: System shall validate stock and prices server-side at cart/checkout.
- FR-CART-03: System shall calculate subtotal, discounts, shipping, taxes, total server-side.
- FR-CART-04: System shall support coupon validation and idempotent application.
- FR-CART-05: Checkout shall collect address, shipping method, payment method, and produce immutable order snapshot.

### 3.5 Payments
- FR-PAY-01: System shall create payment intents/orders server-side.
- FR-PAY-02: System shall verify payment signature/status server-side with provider.
- FR-PAY-03: System shall process webhooks idempotently and verify signatures.
- FR-PAY-04: System shall prevent duplicate captures/refunds/order creation.
- FR-PAY-05: System shall store payment transactions, states, and gateway references.
- FR-PAY-06: System shall support refunds (full/partial) with audit trail.
- FR-PAY-07: System shall support COD flag (disabled by default until configured).
- FR-PAY-08: Frontend shall never be trusted for payment success or amount.

### 3.6 Orders
- FR-ORD-01: System shall create unique order numbers and immutable order item snapshots.
- FR-ORD-02: System shall enforce controlled order state transitions.
- FR-ORD-03: System shall maintain order status history with actor/timestamp/reason.
- FR-ORD-04: Customer shall view order history/details/tracking/invoice.
- FR-ORD-05: Admin shall search/filter/update/assign/cancel/export orders.
- FR-ORD-06: System shall handle cancellations with inventory/payment side effects.

### 3.7 Manufacturing and inventory
- FR-MFG-01: System shall manage raw materials (phase-gated depth).
- FR-MFG-02: System shall manage BOMs and production orders/batches.
- FR-MFG-03: Production completion shall create/update finished-goods inventory transactionally.
- FR-MFG-04: System shall record QC pass/reject and rejected-goods handling.
- FR-INV-01: System shall maintain inventory ledger (inward/outward/adjust/transfer/reserve/release/damage/return).
- FR-INV-02: System shall compute available stock = on_hand - reserved - damaged (minus other non-sellable states as defined).
- FR-INV-03: System shall prevent negative sellable stock.
- FR-INV-04: System shall support low-stock thresholds and alerts.
- FR-INV-05: System shall support batch/SKU traceability.

### 3.8 Warehouse fulfillment
- FR-WH-01: Warehouse shall view assigned order queues.
- FR-WH-02: System shall generate picking lists and assign tasks.
- FR-WH-03: Warehouse shall confirm pick/pack with SKU/quantity verification (barcode-ready).
- FR-WH-04: System shall capture package weight/dimensions.
- FR-WH-05: System shall create shipment/label/AWB via delivery adapter.
- FR-WH-06: Warehouse shall confirm dispatch/handover.
- FR-WH-07: System shall process returns receipt/inspection and restock/dispose decisions.

### 3.9 Shipping/logistics
- FR-SHIP-01: System shall support pluggable delivery-partner adapters.
- FR-SHIP-02: System shall check serviceability and fetch rates (when provider configured).
- FR-SHIP-03: System shall create/cancel shipments, labels, AWB, pickup requests.
- FR-SHIP-04: System shall ingest tracking webhooks idempotently and verify signatures where supported.
- FR-SHIP-05: System shall support RTO/NDR/failed-delivery states.

### 3.10 Returns/refunds/support
- FR-RET-01: Customer shall request return/cancel per policy/state rules.
- FR-RET-02: Admin/Warehouse shall inspect and disposition returns.
- FR-RET-03: System shall issue refund/replacement based on inspection/payment rules.
- FR-SUP-01: System shall provide contact/support tickets and policy pages.

### 3.11 Notifications/reports/admin
- FR-NOT-01: System shall send order/payment/shipment/refund notifications (email/SMS/WhatsApp pluggable).
- FR-RPT-01: Admin shall view/export sales/order/inventory/payment/tax/shipping/refund reports.
- FR-ADM-01: Admin shall manage roles/permissions/configurations with audit logging.

## 4. Non-functional requirements

### 4.1 Security
- NFR-SEC-01: TLS in production; secrets via env/secret manager.
- NFR-SEC-02: RBAC on every protected endpoint; deny by default.
- NFR-SEC-03: Input validation, output encoding, SQLi/XSS/CSRF protections as applicable.
- NFR-SEC-04: Signed webhook verification; idempotency keys/event dedupe.
- NFR-SEC-05: Audit logs for sensitive admin/financial/inventory actions.
- NFR-SEC-06: No secrets/PII/payment data in logs.

### 4.2 Reliability and consistency
- NFR-REL-01: DB transactions for order/payment/inventory critical paths.
- NFR-REL-02: Optimistic locking or equivalent for concurrent stock updates.
- NFR-REL-03: Retry with backoff for transient integration/notification failures.
- NFR-REL-04: Outbox/idempotency pattern for webhooks and async side effects.

### 4.3 Performance
- NFR-PERF-01: Paginated list endpoints; default 20, max 100.
- NFR-PERF-02: Indexed search/filter columns.
- NFR-PERF-03: No N+1 queries on critical list/detail endpoints.
- NFR-PERF-04: Cache safe read-heavy catalog/config data where appropriate.

### 4.4 Maintainability
- NFR-MAIN-01: Modular monolith, clean architecture, SOLID.
- NFR-MAIN-02: Controllers thin; business logic in services/domain.
- NFR-MAIN-03: API versioning `/api/v1`.
- NFR-MAIN-04: Flyway-owned schema; backward-compatible migrations.

### 4.5 Usability/accessibility
- NFR-UX-01: Responsive mobile-first customer UI.
- NFR-UX-02: Operational warehouse UI with large actions and clear states.
- NFR-UX-03: Consistent design system/components.

### 4.6 Testability/observability
- NFR-TEST-01: Unit/integration/e2e tests for critical flows.
- NFR-OBS-01: Health/readiness endpoints, structured logs, correlation IDs.

## 5. External interface requirements

- **Payments:** Razorpay/Cashfree/PayU (adapters; sandbox). 
- **Logistics:** Shiprocket/Delhivery/Blue Dart/DTDC/Xpressbees (adapters; sandbox).
- **Comms:** SMTP email, SMS, WhatsApp Business API (configurable).
- **Storage:** S3-compatible object storage for images/documents.
- **Analytics:** Google Analytics (configurable).

## 6. Data requirements

- PostgreSQL normalized schema, FK/unique/index constraints.
- Money: `numeric(19,4)`. Timestamps: `timestamptz` UTC.
- Soft delete where retention required.
- Immutable snapshots for order items/payment totals.

## 7. Pending confirmations (before implementation phases)

- GST pricing model (inclusive/exclusive), GSTIN/invoice fields, COD policy.
- First payment/shipping provider priority when selected.
- Manufacturing v1 depth confirmation (light vs full BOM/costing).
- Barcode/bin-location scope for v1 warehouse.
- Auth method details (OTP/email-only/2FA) for Phase 5.
