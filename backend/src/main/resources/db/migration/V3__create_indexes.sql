-- Query-driven composite indexes for MySQL 8.4.
-- MySQL automatically indexes foreign-key columns; these indexes add ordering,
-- status filtering, and multi-column predicate coverage required by the APIs.

-- Customer address list ordered by default flag and recent updates.
CREATE INDEX idx_customer_address_user_default
    ON customer_address (user_id, is_default DESC, updated_at DESC);

-- Two-level menu tree ordered by parent and display order.
CREATE INDEX idx_menu_category_store_parent_sort
    ON menu_category (store_id, parent_id, sort_order, category_id);

-- Store menu availability and category browsing.
CREATE INDEX idx_menu_item_category_available
    ON menu_item (category_id, is_available, item_id);

-- Customer order history, default reverse chronological ordering.
CREATE INDEX idx_orders_user_created
    ON orders (user_id, created_at DESC, order_id DESC);

-- Merchant workbench grouped by lifecycle status and recent updates.
CREATE INDEX idx_orders_store_status_updated
    ON orders (store_id, status, updated_at DESC, order_id DESC);

-- Store analytics date windows and paid-order trend scans.
CREATE INDEX idx_orders_store_status_created
    ON orders (store_id, status, created_at, order_id);

-- Store-customer joins for set operations and relational division.
CREATE INDEX idx_orders_store_user_status
    ON orders (store_id, user_id, status);

-- Order snapshot hydration ordered by stable detail ID.
CREATE INDEX idx_order_item_order
    ON order_item (order_id, order_item_id);

-- Dish sales ranking and item deletion support.
CREATE INDEX idx_order_item_item
    ON order_item (item_id);

-- Active courier workload and rest-transition checks.
CREATE INDEX idx_delivery_courier_active
    ON delivery (courier_id, delivered_at, order_id);

-- Unclaimed delivery-pool snapshot ordered by creation time.
CREATE INDEX idx_delivery_pool_unclaimed
    ON delivery (courier_id, created_at DESC, order_id);
