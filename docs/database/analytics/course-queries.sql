-- QuickBite Merchant Analytics: nine required SQL query categories (single-store scope).
-- Usage (MySQL 8.4 client):
--   1. Run directly with defaults (store 1): mysql -u... -p... quickbite < course-queries.sql
--   2. Override store before sourcing, or via --init-command="SET @storeId=2".
-- All order business metrics use paid statuses only:
--   PAID, PREPARING, READY, DELIVERING, DELIVERED (excludes PENDING_PAYMENT and CANCELLED).

SET @storeId := COALESCE(@storeId, 1);

-- ============================================================================
-- Category 1: Single-table queries
-- Card: Paid order KPI summary (orders table only)
-- ============================================================================
SELECT COUNT(*) AS paid_order_count,
       COALESCE(SUM(o.total_amount), 0) AS revenue,
       ROUND(AVG(o.total_amount), 2) AS average_order_value,
       CURRENT_DATE AS as_of_date
  FROM orders o
 WHERE o.store_id = @storeId
   AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED');

-- ============================================================================
-- Category 2: Join queries (inner, outer, self)
-- 2a. INNER JOIN: customer spending ranking (top 10)
-- ============================================================================
SELECT u.user_id, u.full_name,
       COUNT(*) AS order_count,
       SUM(o.total_amount) AS revenue
  FROM orders o
  INNER JOIN app_user u ON u.user_id = o.user_id
 WHERE o.store_id = @storeId
   AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
 GROUP BY u.user_id, u.full_name
 ORDER BY revenue DESC, u.user_id
 LIMIT 10;

-- 2b. OUTER JOIN: menu items without paid sales (LEFT JOIN)
SELECT mi.item_id, mi.name AS item_name, mc.category_id, mc.name AS category_name
  FROM menu_category mc
  JOIN menu_item mi ON mi.category_id = mc.category_id
  LEFT JOIN (
      order_item oi
      JOIN orders o
        ON o.order_id = oi.order_id
       AND o.store_id = @storeId
       AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
  ) ON oi.item_id = mi.item_id
 WHERE mc.store_id = @storeId
 GROUP BY mi.item_id, mi.name, mc.category_id, mc.name
HAVING COUNT(oi.order_item_id) = 0
 ORDER BY mi.item_id
 LIMIT 50;

-- 2c. SELF JOIN: menu category and its parent category
SELECT c.category_id, c.name AS category_name, c.parent_id, p.name AS parent_name
  FROM menu_category c
  LEFT JOIN menu_category p
         ON p.category_id = c.parent_id
        AND p.store_id = c.store_id
 WHERE c.store_id = @storeId
 ORDER BY c.sort_order, c.category_id
 LIMIT 50;

-- ============================================================================
-- Category 3: Aggregate functions with GROUP BY and ORDER BY
-- Card: Dish units and revenue ranking by order-time price snapshot
-- ============================================================================
SELECT oi.item_id, oi.item_name,
       SUM(oi.quantity) AS units_sold,
       SUM(oi.quantity * oi.unit_price) AS revenue
  FROM orders o
  JOIN order_item oi ON oi.order_id = o.order_id
 WHERE o.store_id = @storeId
   AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
 GROUP BY oi.item_id, oi.item_name
 ORDER BY revenue DESC, units_sold DESC, oi.item_name
 LIMIT 10;

-- ============================================================================
-- Category 4: Date and time functions
-- 4a. Paid-order daily trend over the last 30 calendar days by paid_at
--     (backend pads calendar dates with zero orders; raw SQL lists non-zero days)
-- ============================================================================
SELECT DATE(o.paid_at) AS metric_date,
       COUNT(*) AS order_count,
       SUM(o.total_amount) AS revenue
  FROM orders o
 WHERE o.store_id = @storeId
   AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
   AND o.paid_at >= DATE_SUB(CURDATE(), INTERVAL 29 DAY)
   AND o.paid_at < DATE_ADD(CURDATE(), INTERVAL 1 DAY)
 GROUP BY DATE(o.paid_at)
 ORDER BY metric_date;

-- 4b. Average delivery minutes from pickup to delivery over the last 30 days
SELECT COUNT(*) AS completed_delivery_count,
       ROUND(AVG(
           TIMESTAMPDIFF(SECOND, d.picked_up_at, d.delivered_at) / 60.0
       ), 1) AS average_delivery_minutes
  FROM orders o
  JOIN delivery d ON d.order_id = o.order_id
 WHERE o.store_id = @storeId
   AND o.status = 'DELIVERED'
   AND d.picked_up_at IS NOT NULL
   AND d.delivered_at IS NOT NULL
   AND d.delivered_at >= DATE_SUB(CURDATE(), INTERVAL 29 DAY)
   AND d.delivered_at < DATE_ADD(CURDATE(), INTERVAL 1 DAY);

-- ============================================================================
-- Category 5: Subqueries (non-correlated scalar subquery)
-- Card: Menu items priced above the store-wide average price
-- ============================================================================
SELECT mi.item_id, mi.name AS item_name, mc.name AS category_name, mi.price
  FROM menu_item mi
  JOIN menu_category mc ON mc.category_id = mi.category_id
 WHERE mc.store_id = @storeId
   AND mi.price > (
       SELECT AVG(mi2.price)
         FROM menu_item mi2
         JOIN menu_category mc2 ON mc2.category_id = mi2.category_id
        WHERE mc2.store_id = @storeId
   )
 ORDER BY mi.price DESC, mi.item_id
 LIMIT 50;

-- ============================================================================
-- Category 6: Correlated subqueries
-- Card: Menu items priced above their own category average price
-- ============================================================================
SELECT mi.item_id, mi.name AS item_name, mc.name AS category_name, mi.price
  FROM menu_item mi
  JOIN menu_category mc ON mc.category_id = mi.category_id
 WHERE mc.store_id = @storeId
   AND mi.price > (
       SELECT AVG(mi2.price)
         FROM menu_item mi2
        WHERE mi2.category_id = mi.category_id
   )
 ORDER BY mc.category_id, mi.price DESC, mi.item_id
 LIMIT 50;

-- ============================================================================
-- Category 7: Set operations (UNION, INTERSECT, EXCEPT)
-- Homogeneous customer_id operands: paid-order customers vs review customers
-- ============================================================================
-- 7a. UNION: customers who either placed a paid order or wrote a review
SELECT u.user_id, u.full_name AS customer_name
  FROM (
      SELECT o.user_id
        FROM orders o
       WHERE o.store_id = @storeId
         AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
       UNION
      SELECT o.user_id
        FROM orders o
        JOIN review r ON r.order_id = o.order_id
       WHERE o.store_id = @storeId
         AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
  ) AS audience
  JOIN app_user u ON u.user_id = audience.user_id
 ORDER BY u.full_name, u.user_id
 LIMIT 50;

-- 7b. INTERSECT: customers who both placed a paid order and wrote a review
SELECT u.user_id, u.full_name AS customer_name
  FROM (
      SELECT o.user_id
        FROM orders o
       WHERE o.store_id = @storeId
         AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
      INTERSECT
      SELECT o.user_id
        FROM orders o
        JOIN review r ON r.order_id = o.order_id
       WHERE o.store_id = @storeId
         AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
  ) AS audience
  JOIN app_user u ON u.user_id = audience.user_id
 ORDER BY u.full_name, u.user_id
 LIMIT 50;

-- 7c. EXCEPT: customers who placed a paid order but have not written a review
SELECT u.user_id, u.full_name AS customer_name
  FROM (
      SELECT o.user_id
        FROM orders o
       WHERE o.store_id = @storeId
         AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
       EXCEPT
      SELECT o.user_id
        FROM orders o
        JOIN review r ON r.order_id = o.order_id
       WHERE o.store_id = @storeId
         AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
  ) AS audience
  JOIN app_user u ON u.user_id = audience.user_id
 ORDER BY u.full_name, u.user_id
 LIMIT 50;

-- ============================================================================
-- Category 8: Multi-table join queries
-- Card: Recent paid-order fulfillment overview across six distinct tables
-- (orders, store, app_user, delivery, courier, review; app_user joined twice)
-- ============================================================================
SELECT o.order_id, s.name AS store_name,
       u.full_name AS customer_name,
       o.status, o.total_amount, o.payment_method,
       cu.full_name AS courier_name,
       d.picked_up_at, d.delivered_at, r.rating
  FROM orders o
  JOIN store s ON s.store_id = o.store_id
  JOIN app_user u ON u.user_id = o.user_id
  LEFT JOIN delivery d ON d.order_id = o.order_id
  LEFT JOIN courier c ON c.user_id = d.courier_id
  LEFT JOIN app_user cu ON cu.user_id = c.user_id
  LEFT JOIN review r ON r.order_id = o.order_id
 WHERE o.store_id = @storeId
   AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
 ORDER BY o.created_at DESC, o.order_id DESC
 LIMIT 10;

-- ============================================================================
-- Category 9: Division queries
-- Card: Customers who bought from every non-empty direct-item category in this store
-- ============================================================================
SELECT u.user_id, u.full_name AS customer_name
  FROM app_user u
 WHERE EXISTS (
       SELECT 1
         FROM orders o0
        WHERE o0.user_id = u.user_id
          AND o0.store_id = @storeId
          AND o0.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
   )
   AND EXISTS (
       SELECT 1
         FROM menu_category mc0
        WHERE mc0.store_id = @storeId
          AND EXISTS (
              SELECT 1
                FROM menu_item mi0
               WHERE mi0.category_id = mc0.category_id
          )
   )
   AND NOT EXISTS (
       SELECT 1
         FROM menu_category mc
        WHERE mc.store_id = @storeId
          AND EXISTS (
              SELECT 1
                FROM menu_item required_item
               WHERE required_item.category_id = mc.category_id
          )
          AND NOT EXISTS (
              SELECT 1
                FROM orders o
                JOIN order_item oi ON oi.order_id = o.order_id
                JOIN menu_item mi ON mi.item_id = oi.item_id
               WHERE o.user_id = u.user_id
                 AND o.store_id = @storeId
                 AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                 AND mi.category_id = mc.category_id
          )
   )
 ORDER BY u.full_name, u.user_id
 LIMIT 50;
