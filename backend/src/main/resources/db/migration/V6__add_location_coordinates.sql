-- Reliable map locations: persist coordinates on stores and customer addresses,
-- and snapshot delivery coordinates on orders so deleted addresses cannot break tracking.

ALTER TABLE store
    ADD COLUMN latitude DECIMAL(10, 7) NULL AFTER address,
    ADD COLUMN longitude DECIMAL(10, 7) NULL AFTER latitude;

ALTER TABLE customer_address
    ADD COLUMN latitude DECIMAL(10, 7) NULL AFTER address_line,
    ADD COLUMN longitude DECIMAL(10, 7) NULL AFTER latitude;

ALTER TABLE orders
    ADD COLUMN delivery_latitude DECIMAL(10, 7) NULL AFTER delivery_address,
    ADD COLUMN delivery_longitude DECIMAL(10, 7) NULL AFTER delivery_latitude;

UPDATE store
   SET latitude = CASE store_id
                      WHEN 1 THEN 31.2335000
                      WHEN 2 THEN 31.2397000
                      WHEN 3 THEN 31.2381000
                      ELSE 31.2304000
                  END,
       longitude = CASE store_id
                       WHEN 1 THEN 121.4752000
                       WHEN 2 THEN 121.4998000
                       WHEN 3 THEN 121.4516000
                       ELSE 121.4737000
                   END;

UPDATE customer_address
   SET latitude = CASE address_id
                      WHEN 1 THEN 31.2331000
                      WHEN 2 THEN 31.2350000
                      WHEN 3 THEN 31.2155000
                      WHEN 4 THEN 31.2185000
                      WHEN 5 THEN 31.2995000
                      ELSE 31.2304000
                  END,
       longitude = CASE address_id
                       WHEN 1 THEN 121.4669000
                       WHEN 2 THEN 121.5055000
                       WHEN 3 THEN 121.4613000
                       WHEN 4 THEN 121.4172000
                       WHEN 5 THEN 121.5145000
                       ELSE 121.4737000
                   END;

UPDATE orders o
  JOIN customer_address a ON a.address_id = o.address_id
   SET o.delivery_latitude = a.latitude,
       o.delivery_longitude = a.longitude;

UPDATE orders o
  JOIN store s ON s.store_id = o.store_id
   SET o.delivery_latitude = s.latitude,
       o.delivery_longitude = s.longitude
 WHERE o.delivery_latitude IS NULL
    OR o.delivery_longitude IS NULL;

ALTER TABLE store
    MODIFY COLUMN latitude DECIMAL(10, 7) NOT NULL,
    MODIFY COLUMN longitude DECIMAL(10, 7) NOT NULL,
    ADD CONSTRAINT ck_store_latitude CHECK (latitude BETWEEN -90 AND 90),
    ADD CONSTRAINT ck_store_longitude CHECK (longitude BETWEEN -180 AND 180);

ALTER TABLE customer_address
    MODIFY COLUMN latitude DECIMAL(10, 7) NOT NULL,
    MODIFY COLUMN longitude DECIMAL(10, 7) NOT NULL,
    ADD CONSTRAINT ck_customer_address_latitude CHECK (latitude BETWEEN -90 AND 90),
    ADD CONSTRAINT ck_customer_address_longitude CHECK (longitude BETWEEN -180 AND 180);

ALTER TABLE orders
    MODIFY COLUMN delivery_latitude DECIMAL(10, 7) NOT NULL,
    MODIFY COLUMN delivery_longitude DECIMAL(10, 7) NOT NULL,
    ADD CONSTRAINT ck_orders_delivery_latitude CHECK (delivery_latitude BETWEEN -90 AND 90),
    ADD CONSTRAINT ck_orders_delivery_longitude CHECK (delivery_longitude BETWEEN -180 AND 180);
