-- Query-driven covering index for store-scoped paid_at trend windows.

CREATE INDEX idx_orders_store_status_paid_at
    ON orders (store_id, status, paid_at, total_amount);
