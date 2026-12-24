# Database — Sanvi Masale (Phase 1)

## Platform

- Database: PostgreSQL 16.16
- ORM: Hibernate / Spring Data JPA 7.4 (managed by Spring Boot 4.2.1)
- Connection pool: HikariCP
- Migrations: Flyway (Spring Boot starter)

## Configuration

`backend/src/main/resources/application.yml` binds the datasource entirely to
environment variables:

```yaml
spring:
  datasource:
    url: ${DB_URL}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
  flyway:
    enabled: true
    locations: classpath:db/migration
    baseline-on-migrate: false
    validate-on-migrate: true
    out-of-order: false
    clean-disabled: true
  jpa:
    open-in-view: false
    hibernate:
      ddl-auto: validate
```

No default database credentials are shipped. `DB_URL`/`DB_USERNAME`/`DB_PASSWORD`
must be provided through environment variables (`.env` locally, Compose
environment in Docker).

## Flyway strategy

Flyway owns every schema change. Baseline migration `V1__baseline.sql`
establishes the migration history explicitly:

```sql
CREATE SCHEMA IF NOT EXISTS public;
```

Domain tables are introduced with the database design phase; no business
entities or placeholder tables are created in Phase 1. Rules:

- Migration files are versioned `V<version>__<description>.sql`.
- `baseline-on-migrate: false`; `clean-disabled: true` in all environments.
- `validate-on-migrate: true` so invalid migrations fail startup.
- Never edit an applied migration; add a new version instead.
- JPA `ddl-auto=validate` (Flyway, not Hibernate, owns the schema).

## Naming and schema conventions (for future schema work)

- Tables: snake_case, plural nouns (e.g. `customers`, `order_items`).
- Primary keys: `id`, UUID or bigserial per domain decision.
- Foreign keys: `<table>_<column>_fk`.
- Indexes: `idx_<table>_<column>`.
- Unique constraints: `uq_<table>_<column>`.
- Timestamps: `created_at` and `updated_at` (`timestamptz`) on every table.
- Soft deletes: `deleted_at` timestamptz where business rules require retention.
- Monetary amounts: `numeric(19,4)`, never `float`/`double`.
- Timezones: `timestamptz`; application timezone UTC.

## Domain groups (documented only; implemented later)

Users/roles/permissions, customers/addresses, admin/warehouse employees,
products/categories/variants/images/SKUs, raw materials/BOM/production orders/
manufacturing batches, warehouses/locations/inventory/stock movements,
carts/cart items, orders/order items/order status history,
payments/payment transactions/refunds, shipments/delivery partners/tracking
events, coupons/discounts, reviews, returns/return items, invoices,
notifications, audit logs.

## Local verification

A private PostgreSQL 16 cluster was initialized on port 5434 with database
`veda` and user `veda` for local verification. `DB_URL` points to
`jdbc:postgresql://localhost:5434/veda`. Flyway applied migration V1 during the
backend test run (`flyway_schema_history` contains one row, version `1`).

## Backups and operations (planned)

- Point-in-time recovery and scheduled `pg_basebackup`/`pg_dump` schedules are
  deployment concerns, not Phase 1 code.
- `flyway_schema_history` must be treated as authoritative; never edit by hand
  in production.
