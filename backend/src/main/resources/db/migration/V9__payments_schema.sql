-- Phase 9 payment integration: sandbox payment transactions, append-only events,
-- idempotent webhook deduplication, and refund records.

CREATE TABLE payment_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders(id),
    customer_id UUID NOT NULL REFERENCES users(id),
    provider VARCHAR(24) NOT NULL DEFAULT 'SANDBOX',
    mode VARCHAR(16) NOT NULL DEFAULT 'SANDBOX',
    method VARCHAR(24) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'CREATED',
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    provider_order_id VARCHAR(100) NOT NULL UNIQUE,
    provider_payment_id VARCHAR(100),
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    failure_reason VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_pt_method CHECK (method IN ('UPI', 'CARD', 'NETBANKING')),
    CONSTRAINT ck_pt_status CHECK (status IN ('CREATED', 'PENDING', 'CAPTURED', 'FAILED', 'REFUNDED', 'PARTIALLY_REFUNDED')),
    CONSTRAINT ck_pt_amount CHECK (amount > 0),
    CONSTRAINT ck_pt_currency CHECK (currency = 'INR'),
    CONSTRAINT ck_pt_sandbox_only CHECK (provider = 'SANDBOX' AND mode = 'SANDBOX')
);

CREATE UNIQUE INDEX uq_pt_one_non_failed_per_order
    ON payment_transactions(order_id)
    WHERE status <> 'FAILED';
CREATE INDEX idx_pt_customer ON payment_transactions(customer_id, created_at DESC);

CREATE TABLE payment_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id UUID NOT NULL REFERENCES payment_transactions(id),
    event_type VARCHAR(48) NOT NULL,
    from_status VARCHAR(24),
    to_status VARCHAR(24) NOT NULL,
    provider_event_id VARCHAR(128),
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_payment_events_provider_event
    ON payment_events(provider_event_id)
    WHERE provider_event_id IS NOT NULL;
CREATE INDEX idx_payment_events_tx ON payment_events(transaction_id, created_at ASC);

CREATE TABLE payment_refunds (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id UUID NOT NULL REFERENCES payment_transactions(id),
    order_id UUID NOT NULL REFERENCES orders(id),
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    reason VARCHAR(255),
    status VARCHAR(24) NOT NULL DEFAULT 'PROCESSED',
    provider_refund_id VARCHAR(100) NOT NULL UNIQUE,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_refunds_amount CHECK (amount > 0),
    CONSTRAINT ck_refunds_currency CHECK (currency = 'INR'),
    CONSTRAINT ck_refunds_status CHECK (status = 'PROCESSED')
);

CREATE INDEX idx_refunds_tx ON payment_refunds(transaction_id, created_at DESC);

CREATE TABLE webhook_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    provider VARCHAR(24) NOT NULL,
    provider_event_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(48) NOT NULL,
    payload_hash VARCHAR(64) NOT NULL,
    signature_verified BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(24) NOT NULL DEFAULT 'RECEIVED',
    error_message VARCHAR(255),
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    processed_at TIMESTAMPTZ,
    CONSTRAINT uq_webhook_events_provider_event UNIQUE (provider, provider_event_id),
    CONSTRAINT ck_webhook_status CHECK (status IN ('RECEIVED', 'PROCESSED', 'REJECTED'))
);

CREATE OR REPLACE FUNCTION prevent_payment_log_mutation() RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Payment event logs are immutable';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_payment_events_immutable
    BEFORE UPDATE OR DELETE ON payment_events
    FOR EACH ROW EXECUTE FUNCTION prevent_payment_log_mutation();

CREATE TRIGGER trg_webhook_events_immutable
    BEFORE UPDATE OR DELETE ON webhook_events
    FOR EACH ROW EXECUTE FUNCTION prevent_payment_log_mutation();

CREATE OR REPLACE FUNCTION prevent_payment_financial_mutation() RETURNS TRIGGER AS $$
BEGIN
    IF NEW.order_id <> OLD.order_id
       OR NEW.customer_id <> OLD.customer_id
       OR NEW.provider <> OLD.provider
       OR NEW.mode <> OLD.mode
       OR NEW.method <> OLD.method
       OR NEW.amount <> OLD.amount
       OR NEW.currency <> OLD.currency
       OR NEW.provider_order_id <> OLD.provider_order_id
       OR NEW.idempotency_key <> OLD.idempotency_key THEN
        RAISE EXCEPTION 'Payment financial fields are immutable';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_payment_transactions_financial_immutable
    BEFORE UPDATE ON payment_transactions
    FOR EACH ROW EXECUTE FUNCTION prevent_payment_financial_mutation();

CREATE OR REPLACE FUNCTION prevent_refund_financial_mutation() RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Refund records are immutable';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_payment_refunds_immutable
    BEFORE UPDATE OR DELETE ON payment_refunds
    FOR EACH ROW EXECUTE FUNCTION prevent_refund_financial_mutation();
