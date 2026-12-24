# Roles and Permissions Matrix — Sanvi Masale (Planned)

**Status:** Draft for approval (Phase 2/3 planning artifact). Enforcement starts at Phase 5 (Auth/RBAC).

## Principles

- Deny by default; least privilege.
- Backend enforces all authorization (never frontend-only).
- Resource-level checks: customers access only own data; warehouse users access only assigned warehouse/tasks unless elevated.
- All sensitive actions are audit-logged (actor, action, entity, before/after where safe, timestamp, IP/device metadata as appropriate).

## Roles

| Role | Description |
|---|---|
| CUSTOMER | End customer using storefront |
| SUPER_ADMIN | Full system owner/admin access |
| ADMIN_OPS | Operations/catalog/orders/promotions/reports |
| MANUFACTURING_MANAGER | Manufacturing, BOM, production, QC, raw materials |
| WAREHOUSE_MANAGER | Warehouse operations oversight, staff/tasks/inventory |
| WAREHOUSE_ASSOCIATE | Assigned fulfillment and inventory execution tasks |
| SUPPORT_AGENT (optional) | Read/support workflows; no config/financial config |

## Permission matrix

| Capability | Customer | Super Admin | Admin/Ops | Mfg Manager | WH Manager | WH Associate | Support |
|---|---:|---:|---:|---:|---:|---:|---:|
| Register/login/manage own profile | Yes | Yes | Yes | Yes | Yes | Yes | Yes |
| Manage own addresses/cart/orders | Yes (own) | No | View/support | No | No | No | View/support |
| View catalog (public) | Yes | Yes | Yes | Yes | Yes | Yes | Yes |
| Manage categories/products/variants/pricing | No | Yes | Yes | No | No | No | No |
| Manage coupons/promotions/banners | No | Yes | Yes | No | No | No | No |
| View customers | No (self) | Yes | Yes | No | Limited | No | Yes |
| Manage customer account status | No | Yes | Yes | No | No | No | Limited |
| View orders | Own only | Yes | Yes | Read | Warehouse-related | Assigned | Yes |
| Confirm/cancel/refund orders | Request only | Yes | Yes | No | No | No | Propose/escalate |
| Configure payment gateways | No | Yes | No | No | No | No | No |
| View payment transactions/refunds | Own only | Yes | Yes | No | No | No | Read |
| Issue refunds | No | Yes | Yes (policy-limited) | No | No | No | No |
| Configure delivery partners | No | Yes | No | No | No | No | No |
| Create shipment/label/AWB | No | Yes | Yes | No | Yes | Yes (assigned) | No |
| Manage raw materials/BOM/production/QC | No | Yes | Read | Yes | Read | No | No |
| View inventory | No | Yes | Yes | Yes | Yes | Yes (warehouse) | No |
| Stock inward/outward/adjust/transfer | No | Yes | Limited | Limited (mfg) | Yes | Yes (assigned) | No |
| Pick/pack/dispatch tasks | No | No | No | No | Assign/monitor | Execute assigned | No |
| Returns receipt/inspection | No | Yes | Yes | No | Yes | Yes (assigned) | Read |
| View/export reports | No | Yes | Yes | Limited mfg | Limited warehouse | No | Limited |
| Manage users/roles/permissions | No | Yes | No | No | No | No | No |
| View audit logs | No | Yes | Limited | No | Limited | No | No |
| Manage system config/secrets refs | No | Yes | No | No | No | No | No |

## Resource-level rules (required)

- **Customer:** can only access own profile, addresses, cart, orders, payments, returns, tickets.
- **Warehouse Associate:** can only see/act on tasks assigned to them or their warehouse queue as configured.
- **Warehouse Manager:** limited to managed warehouse(s).
- **Admin actions:** payment config, role changes, refunds, stock adjustments, and order-state overrides require audit records.
- **Public endpoints:** only health/docs (Phase 1) and explicitly public catalog/auth endpoints (future phases).

## Audit events (minimum)

Auth login/logout/failure/reset, role/permission changes, product/price changes, inventory movements, order state changes, payment/refund state changes, shipment state changes, return disposition, config changes. 
