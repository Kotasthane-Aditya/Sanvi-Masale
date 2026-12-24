# Architecture — Sanvi Masale (Phase 1)

## Goals

A modular monolith with one centralized backend, one PostgreSQL database, and
three independently maintainable portals:

- customer portal (storefront shell)
- admin portal (operations console shell)
- warehouse portal (fulfillment workspace shell)

Phase 1 delivers the secure, documented, observable foundation only. Business
domains (catalog, cart, checkout, payments, orders, inventory, manufacturing,
warehouse fulfillment, logistics integrations, returns, analytics) are added in
later phases, never as premature microservices.

## High-level architecture

```mermaid
flowchart LR
    subgraph Portals
        C[Customer Portal<br/>Next.js 16 :3000]
        A[Admin Portal<br/>Next.js 16 :3001]
        W[Warehouse Portal<br/>Next.js 16 :3002]
    end

    subgraph Backend["Spring Boot 4.2.1 API<br/>Java 21 :8080"]
        H[Health /v1/health]
        D[OpenAPI / Swagger]
        S[Security baseline / CORS]
    end

    subgraph Data["PostgreSQL 16<br/>Flyway migrations"]
        FS[flyway_schema_history]
    end

    C -->|NEXT_PUBLIC_API_URL| Backend
    A -->|NEXT_PUBLIC_API_URL| Backend
    W -->|NEXT_PUBLIC_API_URL| Backend
    Backend --> Data
```

Future integration seams are defined as interfaces/adapters behind the backend:
payment gateway (Razorpay etc.), delivery partners (Shiprocket, Delhivery,
Blue Dart, DTDC, Xpressbees), notifications (SMTP/SMS/WhatsApp), object
storage. None are implemented in Phase 1.

## Layered backend (clean architecture, SOLID)

Package `com.sanvimasale.store`:

| Layer | Responsibility | Contents |
|-------|----------------|----------|
| Application entry | Bootstrap + config | `SanviMasaleApplication`, `AppProperties`, `SecurityConfig`, `OpenApiConfig` |
| Controllers | HTTP in/out only; no business logic | `HealthController` |
| Services | Business rules and orchestration | `HealthService` |
| Common | Cross-cutting behavior | `GlobalExceptionHandler` (ProblemDetail) |
| Config | Type-safe env binding, security, docs | `AppProperties`, `SecurityConfig`, `OpenApiConfig` |
| Resources | DB config, Flyway migrations | `application.yml`, `db/migration/V1__baseline.sql` |

Rules:
- Controllers delegate to services; no business logic in controllers.
- One responsibility per class; constructor injection; records for responses.
- Exceptions handled centrally via `@RestControllerAdvice` → RFC 7807 `ProblemDetail`.
- Validation errors return field maps without leaking internals.
- Logging with SLF4J; no secrets or PII in logs.

## Security baseline

- `sessionCreationPolicy = STATELESS`
- CSRF disabled (stateless JSON API)
- `/api/v1/health`, Swagger UI, `/v3/api-docs`, `/actuator/health`, `/error` permitted; everything else authenticated → 403 until auth is implemented
- CORS allow-list from `CORS_ALLOWED_ORIGINS` env variable; credentials disabled
- Frame options DENY; error responses include no message/stacktrace
- JWT/OAuth2, RBAC, password hashing (BCrypt/Argon2), refresh tokens, rate
  limiting, account lockout, audit logging are scheduled for later phases

## Data ownership

One backend and one database own all domains. Permission isolation between
customer/admin/warehouse is enforced by the backend (planned RBAC), not by
splitting databases. This preserves the modular-monolith decision and avoids
unnecessary microservices.

## Portals

Each portal is an independent Next.js application with its own `package.json`,
lockfile, build output, and deployment unit. Shared UI conventions (typography,
spacing, accent color) are duplicated minimally rather than introducing a
coupled shared package, keeping the portals independently maintainable.

Each portal exposes:
- `/` — portal shell
- `/health` — server-rendered health check calling the backend API
- Brand name configured via `NEXT_PUBLIC_STORE_NAME` (not hardcoded)

No fake business data, placeholder checkouts, or mock payments are used.
