-- Phase 8 checkout completion: customer addresses, immutable order snapshots, status history.

CREATE TABLE customer_addresses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id),
    label VARCHAR(40) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    line1 VARCHAR(200) NOT NULL,
    line2 VARCHAR(200),
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100) NOT NULL,
    postal_code VARCHAR(20) NOT NULL,
    country VARCHAR(3) NOT NULL DEFAULT 'IN',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_addresses_country CHECK (country = 'IN'),
    CONSTRAINT ck_addresses_postal CHECK (postal_code ~ '^[1-9][0-9]{5}$')
);

CREATE UNIQUE INDEX uq_addresses_one_default_per_user
    ON customer_addresses(user_id)
    WHERE is_default = TRUE;
CREATE INDEX idx_addresses_user ON customer_addresses(user_id, created_at DESC);

CREATE TABLE orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_number VARCHAR(32) NOT NULL UNIQUE,
    customer_id UUID NOT NULL REFERENCES users(id),
    status VARCHAR(24) NOT NULL DEFAULT 'PLACED',
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    subtotal NUMERIC(19, 2) NOT NULL,
    discount_total NUMERIC(19, 2) NOT NULL DEFAULT 0,
    tax_total NUMERIC(19, 2) NOT NULL,
    shipping_total NUMERIC(19, 2) NOT NULL,
    grand_total NUMERIC(19, 2) NOT NULL,
    shipping_method VARCHAR(24) NOT NULL,
    payment_method VARCHAR(24) NOT NULL,
    payment_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    shipping_address_snapshot JSONB NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    placed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_orders_status CHECK (status IN ('PLACED', 'CONFIRMED', 'CANCELLED')),
    CONSTRAINT ck_orders_payment_status CHECK (payment_status IN ('PENDING', 'PAID', 'FAILED', 'REFUNDED')),
    CONSTRAINT ck_orders_currency CHECK (currency = 'INR'),
    CONSTRAINT ck_orders_totals_non_negative CHECK (
        subtotal >= 0 AND discount_total >= 0 AND tax_total >= 0
        AND shipping_total >= 0 AND grand_total >= 0)
);

CREATE INDEX idx_orders_customer_placed ON orders(customer_id, placed_at DESC);
CREATE INDEX idx_orders_status ON orders(status);

CREATE TABLE order_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders(id),
    product_id UUID NOT NULL REFERENCES products(id),
    variant_id UUID NOT NULL REFERENCES product_variants(id),
    sku_snapshot VARCHAR(64) NOT NULL,
    name_snapshot VARCHAR(220) NOT NULL,
    variant_title_snapshot VARCHAR(200) NOT NULL,
    quantity INT NOT NULL,
    unit_price NUMERIC(19, 2) NOT NULL,
    mrp_snapshot NUMERIC(19, 2) NOT NULL,
    taxable_value NUMERIC(19, 2) NOT NULL,
    tax_amount NUMERIC(19, 2) NOT NULL,
    discount_amount NUMERIC(19, 2) NOT NULL,
    line_total NUMERIC(19, 2) NOT NULL,
    gst_rate NUMERIC(5, 2) NOT NULL,
    hsn_code VARCHAR(20),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    CONSTRAINT ck_order_items_quantity CHECK (quantity > 0),
    CONSTRAINT ck_order_items_amounts CHECK (
        unit_price > 0 AND mrp_snapshot >= 0 AND taxable_value >= 0
        AND tax_amount >= 0 AND discount_amount >= 0 AND line_total > 0),
    CONSTRAINT ck_order_items_currency CHECK (currency = 'INR')
);

CREATE INDEX idx_order_items_order ON order_items(order_id);

CREATE TABLE order_status_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders(id),
    from_status VARCHAR(24),
    to_status VARCHAR(24) NOT NULL,
    actor_type VARCHAR(24) NOT NULL,
    actor_id UUID,
    reason VARCHAR(255),
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_order_status_history_order ON order_status_history(order_id, created_at ASC);

-- Immutable order snapshots and append-only status history.
CREATE OR REPLACE FUNCTION prevent_order_snapshot_mutation() RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Order snapshots are immutable';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_order_items_immutable
    BEFORE UPDATE OR DELETE ON order_items
    FOR EACH ROW EXECUTE FUNCTION prevent_order_snapshot_mutation();

CREATE TRIGGER trg_order_status_history_immutable
    BEFORE UPDATE OR DELETE ON order_status_history
    FOR EACH ROW EXECUTE FUNCTION prevent_order_snapshot_mutation();

CREATE OR REPLACE FUNCTION prevent_order_totals_mutation() RETURNS TRIGGER AS $$
BEGIN
    IF NEW.order_number <> OLD.order_number
       OR NEW.customer_id <> OLD.customer_id
       OR NEW.currency <> OLD.currency
       OR NEW.subtotal <> OLD.subtotal
       OR NEW.discount_total <> OLD.discount_total
       OR NEW.tax_total <> OLD.tax_total
       OR NEW.shipping_total <> OLD.shipping_total
       OR NEW.grand_total <> OLD.grand_total
       OR NEW.shipping_method <> OLD.shipping_method
       OR NEW.payment_method <> OLD.payment_method
       OR NEW.shipping_address_snapshot <> OLD.shipping_address_snapshot
       OR NEW.idempotency_key <> OLD.idempotency_key
       OR NEW.placed_at <> OLD.placed_at THEN
        RAISE EXCEPTION 'Order financial snapshots are immutable';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_orders_snapshot_immutable
    BEFORE UPDATE ON orders
    FOR EACH ROW EXECUTE FUNCTION prevent_order_totals_mutation();
