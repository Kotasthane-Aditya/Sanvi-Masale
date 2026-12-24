# Lifecycles — Sanvi Masale (Planned)

**Status:** Draft for approval (Phase 2/3 planning artifact)

## 1. Customer order lifecycle

```mermaid
stateDiagram-v2
    [*] --> CART
    CART --> CHECKOUT: checkout started
    CHECKOUT --> PAYMENT_PENDING: order created
    PAYMENT_PENDING --> PAYMENT_FAILED: payment failed/expired
    PAYMENT_PENDING --> CONFIRMED: payment verified (or COD accepted)
    PAYMENT_FAILED --> PAYMENT_PENDING: retry payment
    PAYMENT_FAILED --> CANCELLED: timeout/admin action
    CONFIRMED --> ASSIGNED_TO_WAREHOUSE: admin/system assigns
    ASSIGNED_TO_WAREHOUSE --> PICKING: warehouse accepts
    PICKING --> PACKED: pick verified
    PACKED --> READY_TO_DISPATCH: label/AWB created
    READY_TO_DISPATCH --> SHIPPED: handed to carrier
    SHIPPED --> IN_TRANSIT: carrier event
    IN_TRANSIT --> OUT_FOR_DELIVERY: carrier event
    OUT_FOR_DELIVERY --> DELIVERED: delivery confirmed
    OUT_FOR_DELIVERY --> RTO_IN_PROGRESS: failed delivery/NDR
    IN_TRANSIT --> RTO_IN_PROGRESS: carrier RTO
    RTO_IN_PROGRESS --> RTO_DELIVERED: returned to warehouse
    DELIVERED --> RETURN_REQUESTED: customer requests return
    RETURN_REQUESTED --> RETURN_APPROVED: admin approves
    RETURN_REQUESTED --> RETURN_REJECTED: policy/admin rejects
    RETURN_APPROVED --> RETURN_IN_TRANSIT: pickup/shipment
    RETURN_IN_TRANSIT --> RETURN_RECEIVED: warehouse receives
    RETURN_RECEIVED --> REFUND_PENDING: inspection passed per policy
    RETURN_RECEIVED --> REPLACEMENT_PENDING: replacement approved
    REFUND_PENDING --> REFUNDED: refund completed
    REPLACEMENT_PENDING --> CONFIRMED: replacement order flow
    CONFIRMED --> CANCELLED: admin cancel (pre-dispatch, policy-controlled)
    PAYMENT_PENDING --> CANCELLED: customer/admin cancel
```

### Rules
- Every transition is validated by a state machine; invalid transitions return 409/problem detail.
- Persist `order_status_history` (from, to, actor_type, actor_id, reason, metadata, timestamp).
- Inventory reservation happens at order confirmation (or configured step); release on cancel/failure/expiry.
- Payment success is accepted only after server-side verification/webhook reconciliation.

## 2. Warehouse fulfillment lifecycle

```mermaid
flowchart TD
    A[Confirmed order assigned] --> B[Validate stock reservation]
    B -->|ok| C[Generate pick list]
    B -->|shortage| X[Exception: restock/cancel/partial policy]
    C --> D[Picker picks items]
    D --> E[Scan/verify SKU + qty]
    E -->|mismatch| D
    E --> F[Pack items]
    F --> G[Record weight/dimensions]
    G --> H[Create shipment + label + AWB]
    H --> I[Mark ready to dispatch]
    I --> J[Carrier handover]
    J --> K[Dispatch confirmed]
```

### Rules
- Pick/pack/dispatch actions require warehouse role and assignment/warehouse scope.
- Scan is supported where available; manual verification requires explicit confirmation and audit.
- Shipment creation is idempotent; duplicate label requests must not create duplicate carrier shipments.

## 3. Manufacturing and inventory lifecycle

```mermaid
flowchart LR
    RM[Raw material inward] --> BOM[BOM defined]
    BOM --> PO[Production order planned]
    PO --> WIP[In production / consume materials]
    WIP --> QC[Quality check]
    QC -->|pass| FG[Finished goods batch created]
    QC -->|fail| RJ[Rejected goods recorded]
    FG --> INV[Inventory inward + available stock]
    RJ --> DISP[Rework/scrap/disposition]
```

### Inventory movement rules
- All stock changes create immutable `stock_movement` ledger rows.
- Movement types: INWARD, OUTWARD, RESERVE, RELEASE, ADJUSTMENT, TRANSFER, DAMAGE, RETURN_IN, RETURN_RESTOCK, QC_REJECT.
- `available = on_hand - reserved - damaged - non_sellable` (exact formula finalized in schema phase).
- Order placement/reservation and stock deduction use transactions and concurrency control.
- Production completion atomically consumes raw materials (when modeled) and adds finished goods.

## 4. Payment lifecycle

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PENDING: provider order/session created
    PENDING --> AUTHORIZED: provider authorized
    PENDING --> FAILED: failed/cancelled/expired
    AUTHORIZED --> CAPTURED: captured/verified
    CAPTURED --> REFUND_PENDING: refund requested
    REFUND_PENDING --> PARTIALLY_REFUNDED: partial refund settled
    REFUND_PENDING --> REFUNDED: full refund settled
    PARTIALLY_REFUNDED --> REFUNDED: remaining refunded
```

Rules: server-side verification, signed webhooks, idempotency key/event ID dedupe, immutable transaction log.

## 5. Shipment lifecycle

```mermaid
stateDiagram-v2
    [*] --> NOT_CREATED
    NOT_CREATED --> CREATED: shipment created
    CREATED --> LABEL_GENERATED: label/AWB generated
    LABEL_GENERATED --> PICKUP_SCHEDULED: pickup scheduled
    PICKUP_SCHEDULED --> IN_TRANSIT: picked up
    IN_TRANSIT --> OUT_FOR_DELIVERY
    OUT_FOR_DELIVERY --> DELIVERED
    OUT_FOR_DELIVERY --> NDR
    NDR --> IN_TRANSIT: reattempt
    NDR --> RTO
    IN_TRANSIT --> RTO
    RTO --> RTO_DELIVERED
```

Rules: provider events mapped to internal statuses; unknown events stored and alerted, not dropped. 
