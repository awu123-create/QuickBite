-- Representative application and analytics queries used to verify V3 indexes.
-- Run against a MySQL 8.4 database after V1-V4:
--   mysql -uquickbite -p quickbite < db/verify_indexes.sql

ANALYZE TABLE customer_address, menu_category, menu_item, cart_item,
              orders, order_item, delivery;

-- idx_customer_address_user_default
EXPLAIN ANALYZE
SELECT address_id, label, recipient_name, recipient_phone, city,
       address_line, is_default
  FROM customer_address
 WHERE user_id = 1
 ORDER BY is_default DESC, updated_at DESC;

-- idx_menu_category_store_parent_sort
EXPLAIN ANALYZE
SELECT category_id, store_id, parent_id, name, sort_order
  FROM menu_category
 WHERE store_id = 1
 ORDER BY parent_id, sort_order, category_id;

-- idx_menu_item_category_available
EXPLAIN ANALYZE
SELECT item_id, category_id, name, description, price, image_url, is_available
  FROM menu_item
 WHERE category_id = 7
   AND is_available = 1
 ORDER BY item_id;

-- idx_orders_user_created
EXPLAIN ANALYZE
SELECT order_id, store_id, status, total_amount, created_at
  FROM orders
 WHERE user_id = 1
 ORDER BY created_at DESC, order_id DESC;

-- idx_orders_store_status_updated
EXPLAIN ANALYZE
SELECT order_id, status, contact_name, delivery_address, total_amount, updated_at
  FROM orders
 WHERE store_id = 2
   AND status = 'PAID'
 ORDER BY updated_at DESC, order_id DESC;

-- idx_orders_store_status_created
EXPLAIN ANALYZE
SELECT DATE(created_at) AS day, COUNT(*) AS order_count, SUM(total_amount) AS revenue
  FROM orders
 WHERE store_id = 1
   AND status = 'DELIVERED'
   AND created_at >= DATE_SUB(NOW(), INTERVAL 30 DAY)
 GROUP BY DATE(created_at);

-- idx_orders_store_user_status
EXPLAIN ANALYZE
SELECT DISTINCT user_id
  FROM orders
 WHERE store_id = 1
   AND status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED');

-- idx_order_item_order
EXPLAIN ANALYZE
SELECT order_id, order_item_id, item_id, item_name, unit_price, quantity
  FROM order_item
 WHERE order_id IN (1001, 1002, 1003)
 ORDER BY order_id, order_item_id;

-- idx_delivery_courier_active
EXPLAIN ANALYZE
SELECT order_id, courier_id, assigned_at, delivered_at
  FROM delivery
 WHERE courier_id = 3
   AND delivered_at IS NULL;

-- idx_delivery_pool_unclaimed
EXPLAIN ANALYZE
SELECT d.order_id, d.created_at, o.store_id
  FROM delivery d
  JOIN orders o ON o.order_id = d.order_id
 WHERE d.courier_id IS NULL
   AND o.status = 'READY'
 ORDER BY d.created_at DESC, d.order_id DESC;
