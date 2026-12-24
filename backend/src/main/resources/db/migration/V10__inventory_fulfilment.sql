-- Stock per variant, stock movement log, warehouse order states and locally hosted product images.

ALTER TABLE orders DROP CONSTRAINT ck_orders_status;
ALTER TABLE orders ADD CONSTRAINT ck_orders_status
    CHECK (status IN ('PLACED', 'CONFIRMED', 'PICKING', 'PACKED', 'DISPATCHED', 'DELIVERED', 'CANCELLED'));
ALTER TABLE orders
    ADD COLUMN courier_name VARCHAR(80),
    ADD COLUMN tracking_number VARCHAR(80);

ALTER TABLE product_images DROP CONSTRAINT ck_images_url_format;
ALTER TABLE product_images ADD CONSTRAINT ck_images_url_format CHECK (url ~ '^(https?://|/media/)');

CREATE TABLE inventory (
    variant_id UUID PRIMARY KEY REFERENCES product_variants(id),
    on_hand INTEGER NOT NULL DEFAULT 0,
    reserved INTEGER NOT NULL DEFAULT 0,
    reorder_level INTEGER NOT NULL DEFAULT 10,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_inventory_on_hand CHECK (on_hand >= 0),
    CONSTRAINT ck_inventory_reserved CHECK (reserved >= 0 AND reserved <= on_hand),
    CONSTRAINT ck_inventory_reorder CHECK (reorder_level >= 0)
);

CREATE TABLE stock_movements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    variant_id UUID NOT NULL REFERENCES product_variants(id),
    movement_type VARCHAR(16) NOT NULL,
    quantity INTEGER NOT NULL,
    order_id UUID REFERENCES orders(id),
    note VARCHAR(255),
    actor_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_movement_type CHECK (movement_type IN ('RECEIPT', 'ADJUSTMENT', 'RESERVE', 'RELEASE', 'DISPATCH'))
);

CREATE INDEX idx_stock_movements_variant ON stock_movements(variant_id, created_at DESC);
