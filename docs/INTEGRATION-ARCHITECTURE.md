# Payment & Delivery Integration Architecture — Sanvi Masale (Planned)

**Status:** Draft for approval (Phase 2/3 planning artifact)

## Goals

- Pluggable providers (no core order logic changes when adding provider).
- Secure server-side verification.
- Idempotent webhook processing.
- Sandbox/test mode in development; **no real customer payments or real shipping bookings**.

## 1. Common integration pattern

```mermaid
flowchart LR
    UI[Portal UI] --> API[Backend API]
    API --> Svc[Domain Service]
    Svc --> Port[Provider Interface]
    Port --> Adapters[Provider Adapter]
    Adapters --> Ext[External Provider API]
    Ext --> WH[Webhook Endpoint]
    WH --> Ver[Signature Verify + Idempotency]
    Ver --> Svc
    Svc --> DB[(PostgreSQL)]
```

### Components
- **Provider interface (port):** domain-facing contract (create payment, verify, refund, create shipment, track, etc.).
- **Adapter:** provider-specific HTTP mapping/auth/error handling.
- **Config registry:** enabled provider, credentials reference, mode (sandbox/live), webhook secret; secrets from env/secret manager.
- **Webhook handler:** verify signature, persist raw event, dedupe by provider event ID/idempotency key, enqueue/process safely.
- **Retry policy:** exponential backoff for transient failures; dead-letter/alert for permanent failures.
- **Audit/observability:** request/response metadata without secrets/PII.

## 2. Payment architecture

### Providers (planned adapters)
Razorpay (default candidate), Cashfree, PayU. UPI/cards/netbanking/wallets via gateway capabilities.

### Flow
1. Backend calculates authoritative order total.
2. Backend creates internal payment transaction (`CREATED/PENDING`) and provider order/session.
3. Frontend receives only provider checkout token/order reference.
4. Provider completes checkout UI; frontend returns provider reference.
5. Backend verifies signature/payment status with provider API.
6. Provider webhook confirms final state; webhook handler is idempotent and reconciles.
7. Order becomes confirmed only on verified success.

### Controls
- Never trust frontend amount/status.
- Unique idempotency key per payment attempt.
- Store provider payment/order IDs, signature verification result, status transitions.
- Refunds are server-initiated and tracked as refund records.
- Webhook events stored in `webhook_events` with processing status and hash/event ID uniqueness.

## 3. Delivery architecture

### Providers (planned adapters)
Shiprocket (default candidate), Delhivery, Blue Dart, DTDC, Xpressbees.

### Flow
1. Admin/warehouse requests serviceability/rates (server-side).
2. On pack/ready-to-dispatch, backend creates shipment via adapter.
3. Adapter returns AWB/label/tracking URL; stored on shipment record.
4. Pickup scheduled/cancelled via adapter as needed.
5. Tracking webhooks update normalized shipment status.
6. RTO/NDR events trigger order/return workflows.

### Controls
- Idempotent shipment creation (keyed by order/package).
- Address/phone data validated and minimized.
- Provider downtime handled with retry and manual fallback state.
- Normalized internal status map per provider.

## 4. Notification architecture

- SMTP email first; SMS/WhatsApp adapters later.
- Notifications are async side effects (queue/outbox) and must not block order/payment state transitions.
- Templates versioned; PII minimized.

## 5. Security requirements for integrations

- Credentials in env/secret store; never hardcoded or logged.
- Webhook signature verification mandatory where provider supports it.
- Allowlist/verify webhook source where practical.
- Rate limit webhook endpoints; handle duplicates/replays.
- Encrypt sensitive config at rest in production.

## 6. Sandbox/testing policy

- Use provider sandbox/test credentials only.
- Mock adapters for unit/integration tests.
- Contract tests for adapter mapping.
- No real charges, no real pickups/labels booked during development.
