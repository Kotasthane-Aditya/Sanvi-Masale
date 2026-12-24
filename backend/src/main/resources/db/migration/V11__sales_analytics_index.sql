-- Sales analysis filters and buckets orders by the time they were placed.
CREATE INDEX idx_orders_placed_at ON orders(placed_at);
