-- Primary keys, AUTO_INCREMENT columns, foreign keys, uniqueness, and CHECK rules.

ALTER TABLE app_user ADD CONSTRAINT pk_app_user PRIMARY KEY (user_id);
ALTER TABLE app_user
    MODIFY COLUMN user_id BIGINT NOT NULL AUTO_INCREMENT,
    ADD CONSTRAINT uq_app_user_email UNIQUE (email),
    ADD CONSTRAINT ck_app_user_role
        CHECK (role IN ('CUSTOMER', 'MERCHANT', 'COURIER')),
    ADD CONSTRAINT ck_app_user_email_not_blank
        CHECK (CHAR_LENGTH(TRIM(email)) > 0),
    ADD CONSTRAINT ck_app_user_full_name_not_blank
        CHECK (CHAR_LENGTH(TRIM(full_name)) > 0),
    ADD CONSTRAINT ck_app_user_phone_not_blank
        CHECK (phone IS NULL OR CHAR_LENGTH(TRIM(phone)) > 0);

ALTER TABLE customer_address ADD CONSTRAINT pk_customer_address PRIMARY KEY (address_id);
ALTER TABLE customer_address
    MODIFY COLUMN address_id BIGINT NOT NULL AUTO_INCREMENT,
    ADD CONSTRAINT ck_customer_address_label_not_blank
        CHECK (CHAR_LENGTH(TRIM(label)) > 0),
    ADD CONSTRAINT ck_customer_address_recipient_not_blank
        CHECK (CHAR_LENGTH(TRIM(recipient_name)) > 0),
    ADD CONSTRAINT ck_customer_address_recipient_phone_not_blank
        CHECK (CHAR_LENGTH(TRIM(recipient_phone)) > 0),
    ADD CONSTRAINT ck_customer_address_city_not_blank
        CHECK (CHAR_LENGTH(TRIM(city)) > 0),
    ADD CONSTRAINT ck_customer_address_line_not_blank
        CHECK (CHAR_LENGTH(TRIM(address_line)) > 0),
    ADD CONSTRAINT ck_customer_address_is_default
        CHECK (is_default IN (0, 1));

ALTER TABLE store ADD CONSTRAINT pk_store PRIMARY KEY (store_id);
ALTER TABLE store
    MODIFY COLUMN store_id BIGINT NOT NULL AUTO_INCREMENT,
    ADD CONSTRAINT ck_store_name_not_blank
        CHECK (CHAR_LENGTH(TRIM(name)) > 0),
    ADD CONSTRAINT ck_store_city_not_blank
        CHECK (CHAR_LENGTH(TRIM(city)) > 0),
    ADD CONSTRAINT ck_store_address_not_blank
        CHECK (CHAR_LENGTH(TRIM(address)) > 0),
    ADD CONSTRAINT ck_store_cuisine_type_not_blank
        CHECK (cuisine_type IS NULL OR CHAR_LENGTH(TRIM(cuisine_type)) > 0),
    ADD CONSTRAINT ck_store_phone_not_blank
        CHECK (CHAR_LENGTH(TRIM(phone)) > 0),
    ADD CONSTRAINT ck_store_opening_hours_not_blank
        CHECK (CHAR_LENGTH(TRIM(opening_hours)) > 0),
    ADD CONSTRAINT ck_store_is_open
        CHECK (is_open IN (0, 1));

ALTER TABLE merchant_store
    ADD CONSTRAINT pk_merchant_store PRIMARY KEY (user_id, store_id);

ALTER TABLE menu_category ADD CONSTRAINT pk_menu_category PRIMARY KEY (category_id);
ALTER TABLE menu_category
    MODIFY COLUMN category_id BIGINT NOT NULL AUTO_INCREMENT,
    ADD CONSTRAINT ck_menu_category_name_not_blank
        CHECK (CHAR_LENGTH(TRIM(name)) > 0),
    ADD CONSTRAINT ck_menu_category_sort_nonnegative
        CHECK (sort_order >= 0);

ALTER TABLE menu_item ADD CONSTRAINT pk_menu_item PRIMARY KEY (item_id);
ALTER TABLE menu_item
    MODIFY COLUMN item_id BIGINT NOT NULL AUTO_INCREMENT,
    ADD CONSTRAINT ck_menu_item_name_not_blank
        CHECK (CHAR_LENGTH(TRIM(name)) > 0),
    ADD CONSTRAINT ck_menu_item_price_positive
        CHECK (price > 0),
    ADD CONSTRAINT ck_menu_item_is_available
        CHECK (is_available IN (0, 1));

ALTER TABLE cart_item
    ADD CONSTRAINT pk_cart_item PRIMARY KEY (cart_item_id);
ALTER TABLE cart_item
    MODIFY COLUMN cart_item_id BIGINT NOT NULL AUTO_INCREMENT,
    ADD CONSTRAINT uq_cart_item_user_item UNIQUE (user_id, item_id),
    ADD CONSTRAINT ck_cart_item_quantity
        CHECK (quantity BETWEEN 1 AND 99);

ALTER TABLE orders ADD CONSTRAINT pk_orders PRIMARY KEY (order_id);
ALTER TABLE orders
    MODIFY COLUMN order_id BIGINT NOT NULL AUTO_INCREMENT,
    ADD CONSTRAINT ck_orders_status CHECK (
        status IN (
            'PENDING_PAYMENT',
            'PAID',
            'PREPARING',
            'READY',
            'DELIVERING',
            'DELIVERED',
            'CANCELLED'
        )
    ),
    -- LDM/PDM fixes payment_method as VARCHAR(32) without an enum; only reject blank values.
    ADD CONSTRAINT ck_orders_payment_method_not_blank CHECK (
        payment_method IS NULL OR CHAR_LENGTH(TRIM(payment_method)) > 0
    ),
    ADD CONSTRAINT ck_orders_total_nonnegative
        CHECK (total_amount >= 0);

ALTER TABLE order_item ADD CONSTRAINT pk_order_item PRIMARY KEY (order_item_id);
ALTER TABLE order_item
    MODIFY COLUMN order_item_id BIGINT NOT NULL AUTO_INCREMENT,
    ADD CONSTRAINT ck_order_item_name_not_blank
        CHECK (CHAR_LENGTH(TRIM(item_name)) > 0),
    ADD CONSTRAINT ck_order_item_price_nonnegative
        CHECK (unit_price >= 0),
    ADD CONSTRAINT ck_order_item_quantity
        CHECK (quantity BETWEEN 1 AND 99);

ALTER TABLE courier
    ADD CONSTRAINT pk_courier PRIMARY KEY (user_id),
    ADD CONSTRAINT ck_courier_vehicle_type
        CHECK (vehicle_type IN ('BICYCLE', 'EBIKE', 'MOTORCYCLE')),
    ADD CONSTRAINT ck_courier_is_available
        CHECK (is_available IN (0, 1));

ALTER TABLE delivery
    ADD CONSTRAINT pk_delivery PRIMARY KEY (order_id),
    ADD CONSTRAINT ck_delivery_timestamps CHECK (
        (picked_up_at IS NULL OR assigned_at IS NOT NULL)
        AND (delivered_at IS NULL OR picked_up_at IS NOT NULL)
    );

ALTER TABLE review
    ADD CONSTRAINT pk_review PRIMARY KEY (order_id),
    ADD CONSTRAINT ck_review_rating CHECK (rating BETWEEN 1 AND 5);

ALTER TABLE review_image ADD CONSTRAINT pk_review_image PRIMARY KEY (image_id);
ALTER TABLE review_image
    MODIFY COLUMN image_id BIGINT NOT NULL AUTO_INCREMENT,
    -- API accepts at most six images in array order, so sort_order is zero-based 0..5.
    ADD CONSTRAINT uq_review_image_order_sort UNIQUE (order_id, sort_order),
    ADD CONSTRAINT ck_review_image_url_not_blank
        CHECK (CHAR_LENGTH(TRIM(image_url)) > 0),
    ADD CONSTRAINT ck_review_image_sort_range
        CHECK (sort_order BETWEEN 0 AND 5);

ALTER TABLE customer_address
    ADD CONSTRAINT fk_customer_address_user
        FOREIGN KEY (user_id) REFERENCES app_user (user_id) ON DELETE CASCADE;

ALTER TABLE merchant_store
    ADD CONSTRAINT fk_merchant_store_user
        FOREIGN KEY (user_id) REFERENCES app_user (user_id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_merchant_store_store
        FOREIGN KEY (store_id) REFERENCES store (store_id) ON DELETE CASCADE;

ALTER TABLE menu_category
    ADD CONSTRAINT fk_menu_category_store
        FOREIGN KEY (store_id) REFERENCES store (store_id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_menu_category_parent
        FOREIGN KEY (parent_id) REFERENCES menu_category (category_id) ON DELETE SET NULL;

ALTER TABLE menu_item
    ADD CONSTRAINT fk_menu_item_category
        FOREIGN KEY (category_id) REFERENCES menu_category (category_id) ON DELETE RESTRICT;

ALTER TABLE cart_item
    ADD CONSTRAINT fk_cart_item_user
        FOREIGN KEY (user_id) REFERENCES app_user (user_id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_cart_item_item
        FOREIGN KEY (item_id) REFERENCES menu_item (item_id) ON DELETE CASCADE;

ALTER TABLE orders
    ADD CONSTRAINT fk_orders_user
        FOREIGN KEY (user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_orders_store
        FOREIGN KEY (store_id) REFERENCES store (store_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_orders_address
        FOREIGN KEY (address_id) REFERENCES customer_address (address_id) ON DELETE SET NULL;

ALTER TABLE order_item
    ADD CONSTRAINT fk_order_item_order
        FOREIGN KEY (order_id) REFERENCES orders (order_id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_order_item_item
        FOREIGN KEY (item_id) REFERENCES menu_item (item_id) ON DELETE SET NULL;

ALTER TABLE courier
    ADD CONSTRAINT fk_courier_user
        FOREIGN KEY (user_id) REFERENCES app_user (user_id) ON DELETE CASCADE;

ALTER TABLE delivery
    ADD CONSTRAINT fk_delivery_order
        FOREIGN KEY (order_id) REFERENCES orders (order_id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_delivery_courier
        FOREIGN KEY (courier_id) REFERENCES courier (user_id) ON DELETE SET NULL;

ALTER TABLE review
    ADD CONSTRAINT fk_review_order
        FOREIGN KEY (order_id) REFERENCES orders (order_id) ON DELETE CASCADE;

ALTER TABLE review_image
    ADD CONSTRAINT fk_review_image_review
        FOREIGN KEY (order_id) REFERENCES review (order_id) ON DELETE CASCADE;
