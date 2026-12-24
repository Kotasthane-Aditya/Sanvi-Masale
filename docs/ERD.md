# Database Entity Relationship Design — Sanvi Masale (Planned)

**Status:** Planning artifact with implemented slices: Flyway V1-V8 cover auth (V2-V4), catalog (V5-V6), cart (V7), and customer addresses/immutable orders (V8); online payments, shipments, and manufacturing/inventory tables remain planned.

## Conventions

- PostgreSQL 16, Flyway-owned migrations (`V<version>__<description>.sql`).
- PK: `id` (UUID recommended; `bigint` acceptable where justified). 
- FKs: explicit, indexed. Unique constraints for natural keys (email, sku, order_number, provider_event_id, etc.).
- Timestamps: `created_at timestamptz not null default now()`, `updated_at timestamptz not null default now()`.
- Soft delete: `deleted_at timestamptz null` only where retention/history requires (catalog/users/addresses); financial/order records are immutable/audited, not soft-deleted.
- Money: `numeric(19,4)`. Quantities: `numeric(19,4)` or integer by unit. Currency: `char(3)` default `INR`.
- JSON: `jsonb` only for flexible metadata (gateway payload snapshots, attributes) with caution.
- Enums: PostgreSQL enums or check constraints (decision at implementation; prefer check/text for migration flexibility).
- No floats for money/quantity.

## Domain ERD (high level)

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : has
    ROLES ||--o{ ROLE_PERMISSIONS : grants
    PERMISSIONS ||--o{ ROLE_PERMISSIONS : grants
    USERS ||--o{ REFRESH_TOKENS : owns
    USERS ||--o| CUSTOMERS : profile
    CUSTOMERS ||--o{ ADDRESSES : has
    CUSTOMERS ||--o{ CARTS : owns
    CARTS ||--o{ CART_ITEMS : contains
    PRODUCTS ||--o{ PRODUCT_VARIANTS : has
    PRODUCT_VARIANTS ||--o{ CART_ITEMS : referenced
    CATEGORIES ||--o{ PRODUCTS : classifies
    PRODUCTS ||--o{ PRODUCT_IMAGES : has
    PRODUCT_VARIANTS ||--o{ INVENTORY_ITEMS : stocked_as
    WAREHOUSES ||--o{ INVENTORY_ITEMS : stores
    INVENTORY_ITEMS ||--o{ STOCK_MOVEMENTS : records
    CUSTOMERS ||--o{ ORDERS : places
    ORDERS ||--o{ ORDER_ITEMS : contains
    ORDERS ||--o{ ORDER_STATUS_HISTORY : tracks
    ORDERS ||--o{ PAYMENT_TRANSACTIONS : paid_by
    PAYMENT_TRANSACTIONS ||--o{ REFUNDS : refunds
    ORDERS ||--o{ SHIPMENTS : shipped_as
    SHIPMENTS ||--o{ SHIPMENT_TRACKING_EVENTS : tracks
    ORDERS ||--o{ RETURNS : may_have
    RETURNS ||--o{ RETURN_ITEMS : contains
```

## Core entities (planned)

### Identity / RBAC
| Table | Key fields | Notes |
|---|---|---|
| `users` | id, email, phone, password_hash, status, email_verified_at, phone_verified_at, last_login_at, timestamps, deleted_at | staff + customer auth identities |
| `roles` | id, code (unique), name, description | CUSTOMER,SUPER_ADMIN,ADMIN_OPS,MANUFACTURING_MANAGER,WAREHOUSE_MANAGER,WAREHOUSE_ASSOCIATE,SUPPORT_AGENT |
| `permissions` | id, code (unique), description | e.g. `catalog:write`, `order:refund` |
| `user_roles` | user_id FK, role_id FK | unique(user_id,role_id) |
| `role_permissions` | role_id FK, permission_id FK | unique(role_id,permission_id) |
| `refresh_tokens` | id, user_id FK, token_hash, expires_at, revoked_at, device_info | hashed tokens only |

### Customers
| Table | Key fields | Notes |
|---|---|---|
| `customers` | id, user_id FK unique, first_name, last_name, default_address_id | 1:1 with user |
| `addresses` | id, customer_id FK, name, phone, line1/2, city, state, pincode, country, type, is_default | serviceability fields |

### Catalog
| Table | Key fields | Notes |
|---|---|---|
| `categories` | id, parent_id FK, name, slug unique, status, sort_order | tree/subcategory |
| `products` | id, category_id FK, name, slug unique, description, brand, status, gst_rate, hsn_code, timestamps, deleted_at | base product |
| `product_variants` | id, product_id FK, sku unique, title, attributes jsonb, mrp, selling_price, currency, status | sellable variant |
| `product_images` | id, product_id FK, variant_id FK null, url/key, alt_text, sort_order | object storage key |
| `inventory_items` | id, warehouse_id FK, variant_id FK, on_hand, reserved, damaged, reorder_level | unique(warehouse_id,variant_id) |

### Manufacturing
| Table | Key fields | Notes |
|---|---|---|
| `raw_materials` | id, name, sku unique, unit, reorder_level, status | v1+ |
| `boms` | id, product_variant_id FK, version, status | bill of materials |
| `bom_items` | id, bom_id FK, raw_material_id FK, quantity, unit | |
| `production_orders` | id, bom_id FK, planned_qty, produced_qty, status, planned_start/end | |
| `production_batches` | id, production_order_id FK, batch_code unique, quantity, qc_status, manufactured_at | traceability |
| `qc_inspections` | id, production_batch_id FK, inspector_user_id FK, status, notes | |

### Warehouse / inventory ledger
| Table | Key fields | Notes |
|---|---|---|
| `warehouses` | id, code unique, name, address fields, status | single warehouse v1 |
| `warehouse_locations` | id, warehouse_id FK, code, type(bin/rack/shelf), active | optional v1 depth |
| `warehouse_users` | id, warehouse_id FK, user_id FK, role_scope | assignment |
| `stock_movements` | id, warehouse_id FK, variant_id FK, movement_type, quantity, reference_type, reference_id, batch_id, reason, actor_user_id, created_at | immutable ledger |
| `stock_reservations` | id, order_id FK, variant_id FK, warehouse_id FK, quantity, status, expires_at | prevents oversell |

### Cart / checkout
| Table | Key fields | Notes |
|---|---|---|
| `carts` | id, customer_id FK, status, currency | active/converted |
| `cart_items` | id, cart_id FK, variant_id FK, quantity, unit_price_snapshot | unique(cart_id,variant_id) |

### Orders
| Table | Key fields | Notes |
|---|---|---|
| `orders` | id, order_number unique, customer_id FK, status, currency, subtotal, discount_total, tax_total, shipping_total, grand_total, shipping_address_snapshot jsonb, billing_snapshot jsonb, placed_at | immutable totals snapshot |
| `order_items` | id, order_id FK, variant_id FK, sku_snapshot, name_snapshot, quantity, unit_price, tax_amount, discount_amount, line_total | snapshot |
| `order_status_history` | id, order_id FK, from_status, to_status, actor_type, actor_id, reason, metadata jsonb, created_at | append-only |
| `invoices` | id, order_id FK unique, invoice_number unique, issued_at, pdf_key, totals snapshot | GST-ready |

### Payments
| Table | Key fields | Notes |
|---|---|---|
| `payment_transactions` | id, order_id FK, provider, provider_order_id, provider_payment_id, amount, currency, status, idempotency_key unique, signature_verified, failure_reason, raw_response jsonb | |
| `refunds` | id, payment_transaction_id FK, provider_refund_id, amount, status, reason, idempotency_key unique | |
| `webhook_events` | id, provider, event_type, event_id, dedupe_hash unique, payload jsonb, signature_valid, processed_at, status, error | idempotent processing |

### Shipping
| Table | Key fields | Notes |
|---|---|---|
| `delivery_partners` | id, code unique, name, enabled, mode, config_ref | no secrets in plain text |
| `shipments` | id, order_id FK, delivery_partner_id FK, awb_number, status, label_key, tracking_url, weight, dimensions, pickup_scheduled_at, shipped_at, delivered_at | |
| `shipment_tracking_events` | id, shipment_id FK, provider_event_id, status, location, event_time, payload jsonb | dedupe by provider_event_id |

### Returns / promotions / support
| Table | Key fields | Notes |
|---|---|---|
| `returns` | id, order_id FK, customer_id FK, status, reason, requested_at, approved_at | |
| `return_items` | id, return_id FK, order_item_id FK, quantity, condition, disposition | |
| `coupons` | id, code unique, type, value, min_order_amount, starts_at, ends_at, usage_limit, status | |
| `coupon_redemptions` | id, coupon_id FK, order_id FK, customer_id FK, redeemed_at | |
| `reviews` | id, customer_id FK, product_id FK, rating, comment, status | moderated |
| `support_tickets` | id, customer_id FK, order_id FK null, subject, status, priority | |
| `notifications` | id, user_id FK null, channel, template, payload jsonb, status, sent_at, provider_ref | |
| `audit_logs` | id, actor_user_id, action, entity_type, entity_id, before jsonb, after jsonb, ip, created_at | append-only |

## Indexing (minimum)

- `users(email unique)`, `users(phone unique where present)`
- `product_variants(sku unique)`, `products(slug unique)`, `categories(slug unique)`
- `orders(order_number unique)`, `orders(customer_id, placed_at desc)`, `orders(status)`
- `inventory_items(warehouse_id, variant_id unique)`
- `stock_movements(variant_id, created_at)`, `stock_movements(reference_type, reference_id)`
- `payment_transactions(provider_payment_id)`, `payment_transactions(order_id)`
- `webhook_events(provider, event_id unique/dedupe_hash unique)`
- `shipments(awb_number)`, `shipment_tracking_events(shipment_id, event_time)`

## Integrity rules

- FK constraints for references; restrict/delete rules chosen per domain (never cascade-delete financial history).
- Check constraints for non-negative stock/amounts and valid status values.
- Unique idempotency keys for payment/refund/shipment creation.
- Transactions for order placement, payment confirmation, reservation, stock movement posting.
