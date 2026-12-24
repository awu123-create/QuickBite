-- English demonstration data with dynamic timestamps.
-- All demo accounts use password: demo1234

SET @now = NOW();

INSERT INTO app_user (
    user_id, email, password_hash, full_name, phone, role, created_at, updated_at
)
VALUES
    (1, 'customer@quickbite.test', '$2y$10$Rts.gILzuh/TPbJYRJWu2Oi.AYMMttTuMlG4qQyJzBpPlCXiYLKbi', 'Alex Morgan', '13800001001', 'CUSTOMER', DATE_SUB(@now, INTERVAL 90 DAY), DATE_SUB(@now, INTERVAL 90 DAY)),
    (2, 'merchant@quickbite.test', '$2y$10$Rts.gILzuh/TPbJYRJWu2Oi.AYMMttTuMlG4qQyJzBpPlCXiYLKbi', 'Casey Lin', '13800001002', 'MERCHANT', DATE_SUB(@now, INTERVAL 120 DAY), DATE_SUB(@now, INTERVAL 120 DAY)),
    (3, 'courier@quickbite.test', '$2y$10$Rts.gILzuh/TPbJYRJWu2Oi.AYMMttTuMlG4qQyJzBpPlCXiYLKbi', 'Drew Chen', '13800001003', 'COURIER', DATE_SUB(@now, INTERVAL 80 DAY), DATE_SUB(@now, INTERVAL 80 DAY)),
    (4, 'courier2@quickbite.test', '$2y$10$Rts.gILzuh/TPbJYRJWu2Oi.AYMMttTuMlG4qQyJzBpPlCXiYLKbi', 'Riley Zhou', '13800001004', 'COURIER', DATE_SUB(@now, INTERVAL 70 DAY), DATE_SUB(@now, INTERVAL 70 DAY)),
    (5, 'jamie@quickbite.test', '$2y$10$Rts.gILzuh/TPbJYRJWu2Oi.AYMMttTuMlG4qQyJzBpPlCXiYLKbi', 'Jamie Wu', '13800001005', 'CUSTOMER', DATE_SUB(@now, INTERVAL 60 DAY), DATE_SUB(@now, INTERVAL 60 DAY)),
    (6, 'taylor@quickbite.test', '$2y$10$Rts.gILzuh/TPbJYRJWu2Oi.AYMMttTuMlG4qQyJzBpPlCXiYLKbi', 'Taylor Xu', '13800001006', 'CUSTOMER', DATE_SUB(@now, INTERVAL 55 DAY), DATE_SUB(@now, INTERVAL 55 DAY)),
    (7, 'morgan@quickbite.test', '$2y$10$Rts.gILzuh/TPbJYRJWu2Oi.AYMMttTuMlG4qQyJzBpPlCXiYLKbi', 'Morgan Li', '13800001007', 'CUSTOMER', DATE_SUB(@now, INTERVAL 45 DAY), DATE_SUB(@now, INTERVAL 45 DAY));

INSERT INTO customer_address (
    address_id, user_id, recipient_name, phone, city, district, address_line,
    is_default, created_at, updated_at
)
VALUES
    (1, 1, 'Alex Morgan', '13800001001', 'Shanghai', 'Jing''an', '88 West Nanjing Road, Apt 602', 1, DATE_SUB(@now, INTERVAL 85 DAY), DATE_SUB(@now, INTERVAL 10 DAY)),
    (2, 1, 'Alex Morgan', '13800001001', 'Shanghai', 'Pudong', '16 Century Avenue, Building 3', 0, DATE_SUB(@now, INTERVAL 40 DAY), DATE_SUB(@now, INTERVAL 40 DAY)),
    (3, 5, 'Jamie Wu', '13800001005', 'Shanghai', 'Xuhui', '321 Huaihai Middle Road', 1, DATE_SUB(@now, INTERVAL 58 DAY), DATE_SUB(@now, INTERVAL 58 DAY)),
    (4, 6, 'Taylor Xu', '13800001006', 'Shanghai', 'Changning', '99 Changning Road', 1, DATE_SUB(@now, INTERVAL 50 DAY), DATE_SUB(@now, INTERVAL 50 DAY)),
    (5, 7, 'Morgan Li', '13800001007', 'Shanghai', 'Yangpu', '200 Wujiaochang Road', 1, DATE_SUB(@now, INTERVAL 42 DAY), DATE_SUB(@now, INTERVAL 42 DAY));

INSERT INTO store (
    store_id, name, city, address, description, image_url, is_open, created_at, updated_at
)
VALUES
    (1, 'QuickBite Central Kitchen', 'Shanghai', '18 People Road, Huangpu', 'Signature meals and fresh drinks prepared to order.', '/api/files/stores/quickbite-central.jpg', 1, DATE_SUB(@now, INTERVAL 120 DAY), DATE_SUB(@now, INTERVAL 5 DAY)),
    (2, 'QuickBite Riverside', 'Shanghai', '66 Binjiang Avenue, Pudong', 'Riverside kitchen serving bowls, noodles, and coffee.', '/api/files/stores/quickbite-riverside.jpg', 1, DATE_SUB(@now, INTERVAL 100 DAY), DATE_SUB(@now, INTERVAL 3 DAY)),
    (3, 'QuickBite Jing''an Express', 'Shanghai', '12 Jiaozhou Road, Jing''an', 'Compact neighborhood counter for lunch and dinner.', '/api/files/stores/quickbite-jingan.jpg', 1, DATE_SUB(@now, INTERVAL 65 DAY), DATE_SUB(@now, INTERVAL 2 DAY));

INSERT INTO merchant_store (user_id, store_id, created_at)
VALUES
    (2, 1, DATE_SUB(@now, INTERVAL 120 DAY)),
    (2, 2, DATE_SUB(@now, INTERVAL 100 DAY)),
    (2, 3, DATE_SUB(@now, INTERVAL 65 DAY));

INSERT INTO menu_category (
    category_id, store_id, name, parent_id, sort_order, created_at, updated_at
)
VALUES
    (1, 1, 'Mains', NULL, 1, DATE_SUB(@now, INTERVAL 120 DAY), DATE_SUB(@now, INTERVAL 20 DAY)),
    (2, 1, 'Drinks', NULL, 2, DATE_SUB(@now, INTERVAL 120 DAY), DATE_SUB(@now, INTERVAL 20 DAY)),
    (3, 2, 'Bowls', NULL, 1, DATE_SUB(@now, INTERVAL 100 DAY), DATE_SUB(@now, INTERVAL 15 DAY)),
    (4, 2, 'Drinks', NULL, 2, DATE_SUB(@now, INTERVAL 100 DAY), DATE_SUB(@now, INTERVAL 15 DAY)),
    (5, 3, 'Lunch Sets', NULL, 1, DATE_SUB(@now, INTERVAL 65 DAY), DATE_SUB(@now, INTERVAL 5 DAY)),
    (6, 3, 'Drinks', NULL, 2, DATE_SUB(@now, INTERVAL 65 DAY), DATE_SUB(@now, INTERVAL 5 DAY)),
    (7, 1, 'Rice Bowls', 1, 1, DATE_SUB(@now, INTERVAL 110 DAY), DATE_SUB(@now, INTERVAL 20 DAY)),
    (8, 2, 'Noodle Bowls', 3, 1, DATE_SUB(@now, INTERVAL 95 DAY), DATE_SUB(@now, INTERVAL 15 DAY));

INSERT INTO menu_item (
    item_id, category_id, name, description, price, image_url, is_available, created_at, updated_at
)
VALUES
    (1, 7, 'Herb Chicken Rice', 'Roasted chicken, jasmine rice, and seasonal greens.', 32.00, '/api/files/items/herb-chicken-rice.jpg', 1, DATE_SUB(@now, INTERVAL 120 DAY), DATE_SUB(@now, INTERVAL 10 DAY)),
    (2, 7, 'Black Pepper Beef Rice', 'Tender beef with peppers and steamed rice.', 38.00, '/api/files/items/pepper-beef-rice.jpg', 1, DATE_SUB(@now, INTERVAL 120 DAY), DATE_SUB(@now, INTERVAL 10 DAY)),
    (3, 2, 'Jasmine Iced Tea', 'Cold-brewed jasmine tea with no added sugar.', 12.00, '/api/files/items/jasmine-tea.jpg', 1, DATE_SUB(@now, INTERVAL 120 DAY), DATE_SUB(@now, INTERVAL 10 DAY)),
    (4, 2, 'Fresh Lemonade', 'House lemonade with mint.', 15.00, '/api/files/items/lemonade.jpg', 1, DATE_SUB(@now, INTERVAL 120 DAY), DATE_SUB(@now, INTERVAL 10 DAY)),
    (5, 8, 'Scallion Noodle Bowl', 'Wheat noodles with scallion oil and greens.', 26.00, '/api/files/items/scallion-noodles.jpg', 1, DATE_SUB(@now, INTERVAL 100 DAY), DATE_SUB(@now, INTERVAL 8 DAY)),
    (6, 8, 'Spicy Beef Noodles', 'Slow-braised beef with chili broth.', 36.00, '/api/files/items/spicy-beef-noodles.jpg', 1, DATE_SUB(@now, INTERVAL 100 DAY), DATE_SUB(@now, INTERVAL 8 DAY)),
    (7, 4, 'Americano', 'Freshly brewed dark roast coffee.', 18.00, '/api/files/items/americano.jpg', 1, DATE_SUB(@now, INTERVAL 100 DAY), DATE_SUB(@now, INTERVAL 8 DAY)),
    (8, 4, 'Oat Latte', 'Espresso with steamed oat milk.', 24.00, '/api/files/items/oat-latte.jpg', 1, DATE_SUB(@now, INTERVAL 100 DAY), DATE_SUB(@now, INTERVAL 8 DAY)),
    (9, 5, 'Classic Lunch Set', 'Daily main, side, and tea.', 42.00, '/api/files/items/lunch-set.jpg', 1, DATE_SUB(@now, INTERVAL 65 DAY), DATE_SUB(@now, INTERVAL 5 DAY)),
    (10, 5, 'Vegetable Rice Plate', 'Seasonal vegetables, tofu, and brown rice.', 28.00, '/api/files/items/vegetable-plate.jpg', 1, DATE_SUB(@now, INTERVAL 65 DAY), DATE_SUB(@now, INTERVAL 5 DAY)),
    (11, 6, 'Chrysanthemum Tea', 'Light floral tea served chilled.', 10.00, '/api/files/items/chrysanthemum-tea.jpg', 1, DATE_SUB(@now, INTERVAL 65 DAY), DATE_SUB(@now, INTERVAL 5 DAY)),
    (12, 6, 'Yogurt Drink', 'Plain cultured yogurt with ice.', 14.00, '/api/files/items/yogurt-drink.jpg', 0, DATE_SUB(@now, INTERVAL 65 DAY), DATE_SUB(@now, INTERVAL 4 DAY)),
    (13, 7, 'Seasonal Mushroom Rice', 'Roasted mushrooms and greens over jasmine rice.', 34.00, '/api/files/items/mushroom-rice.jpg', 1, DATE_SUB(@now, INTERVAL 45 DAY), DATE_SUB(@now, INTERVAL 4 DAY));

INSERT INTO courier (user_id, vehicle_type, is_available, created_at, updated_at)
VALUES
    (3, 'EBIKE', 1, DATE_SUB(@now, INTERVAL 80 DAY), DATE_SUB(@now, INTERVAL 2 DAY)),
    (4, 'BICYCLE', 0, DATE_SUB(@now, INTERVAL 70 DAY), DATE_SUB(@now, INTERVAL 1 DAY));

INSERT INTO orders (
    order_id, user_id, store_id, address_id, status, contact_name, contact_phone,
    delivery_address, remark, total_amount, payment_method, paid_at, created_at, updated_at
)
VALUES
    (1001, 1, 1, 1, 'DELIVERED', 'Alex Morgan', '13800001001', '88 West Nanjing Road, Apt 602, Shanghai', 'No cilantro', 76.00, 'CARD', DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 68 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 90 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 20 MINUTE)),
    (1002, 1, 1, 1, 'DELIVERED', 'Alex Morgan', '13800001001', '88 West Nanjing Road, Apt 602, Shanghai', NULL, 91.00, 'WALLET', DATE_SUB(DATE_SUB(@now, INTERVAL 28 DAY), INTERVAL 58 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 28 DAY), INTERVAL 80 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 28 DAY), INTERVAL 15 MINUTE)),
    (1003, 1, 1, 2, 'DELIVERED', 'Alex Morgan', '13800001001', '16 Century Avenue, Building 3, Shanghai', 'Leave at lobby', 76.00, 'CASH', DATE_SUB(DATE_SUB(@now, INTERVAL 20 DAY), INTERVAL 72 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 20 DAY), INTERVAL 95 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 20 DAY), INTERVAL 18 MINUTE)),
    (1004, 5, 1, 3, 'DELIVERED', 'Jamie Wu', '13800001005', '321 Huaihai Middle Road, Shanghai', NULL, 50.00, 'CARD', DATE_SUB(DATE_SUB(@now, INTERVAL 18 DAY), INTERVAL 62 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 18 DAY), INTERVAL 85 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 18 DAY), INTERVAL 18 MINUTE)),
    (1005, 6, 1, 4, 'DELIVERED', 'Taylor Xu', '13800001006', '99 Changning Road, Shanghai', 'Extra cutlery', 79.00, 'WALLET', DATE_SUB(DATE_SUB(@now, INTERVAL 12 DAY), INTERVAL 75 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 12 DAY), INTERVAL 100 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 12 DAY), INTERVAL 20 MINUTE)),
    (1006, 7, 1, 5, 'DELIVERED', 'Morgan Li', '13800001007', '200 Wujiaochang Road, Shanghai', NULL, 50.00, 'CARD', DATE_SUB(DATE_SUB(@now, INTERVAL 8 DAY), INTERVAL 66 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 8 DAY), INTERVAL 90 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 8 DAY), INTERVAL 18 MINUTE)),
    (1007, 1, 2, 1, 'DELIVERED', 'Alex Morgan', '13800001001', '88 West Nanjing Road, Apt 602, Shanghai', NULL, 62.00, 'CARD', DATE_SUB(DATE_SUB(@now, INTERVAL 14 DAY), INTERVAL 70 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 14 DAY), INTERVAL 95 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 14 DAY), INTERVAL 20 MINUTE)),
    (1008, 5, 2, 3, 'DELIVERED', 'Jamie Wu', '13800001005', '321 Huaihai Middle Road, Shanghai', NULL, 60.00, 'WALLET', DATE_SUB(DATE_SUB(@now, INTERVAL 6 DAY), INTERVAL 80 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 6 DAY), INTERVAL 105 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 6 DAY), INTERVAL 20 MINUTE)),
    (1009, 7, 3, 5, 'DELIVERED', 'Morgan Li', '13800001007', '200 Wujiaochang Road, Shanghai', NULL, 52.00, 'CARD', DATE_SUB(DATE_SUB(@now, INTERVAL 4 DAY), INTERVAL 60 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 4 DAY), INTERVAL 85 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 4 DAY), INTERVAL 20 MINUTE)),
    (1010, 1, 1, 1, 'READY', 'Alex Morgan', '13800001001', '88 West Nanjing Road, Apt 602, Shanghai', 'Call on arrival', 50.00, 'CARD', DATE_SUB(@now, INTERVAL 35 MINUTE), DATE_SUB(@now, INTERVAL 50 MINUTE), DATE_SUB(@now, INTERVAL 5 MINUTE)),
    (1011, 5, 1, 3, 'DELIVERING', 'Jamie Wu', '13800001005', '321 Huaihai Middle Road, Shanghai', NULL, 38.00, 'CASH', DATE_SUB(@now, INTERVAL 45 MINUTE), DATE_SUB(@now, INTERVAL 60 MINUTE), DATE_SUB(@now, INTERVAL 12 MINUTE)),
    (1012, 6, 2, 4, 'PAID', 'Taylor Xu', '13800001006', '99 Changning Road, Shanghai', NULL, 42.00, 'WALLET', DATE_SUB(@now, INTERVAL 10 MINUTE), DATE_SUB(@now, INTERVAL 18 MINUTE), DATE_SUB(@now, INTERVAL 10 MINUTE)),
    (1013, 7, 1, 5, 'PENDING_PAYMENT', 'Morgan Li', '13800001007', '200 Wujiaochang Road, Shanghai', NULL, 38.00, NULL, NULL, DATE_SUB(@now, INTERVAL 7 MINUTE), DATE_SUB(@now, INTERVAL 7 MINUTE)),
    (1014, 1, 1, 2, 'CANCELLED', 'Alex Morgan', '13800001001', '16 Century Avenue, Building 3, Shanghai', NULL, 32.00, NULL, NULL, DATE_SUB(DATE_SUB(@now, INTERVAL 3 DAY), INTERVAL 5 MINUTE), DATE_SUB(@now, INTERVAL 3 DAY)),
    (1015, 5, 2, 3, 'PREPARING', 'Jamie Wu', '13800001005', '321 Huaihai Middle Road, Shanghai', 'Less oil', 52.00, 'CARD', DATE_SUB(@now, INTERVAL 22 MINUTE), DATE_SUB(@now, INTERVAL 30 MINUTE), DATE_SUB(@now, INTERVAL 8 MINUTE));

INSERT INTO order_item (order_item_id, order_id, item_id, item_name, unit_price, quantity)
VALUES
    (1, 1001, 1, 'Herb Chicken Rice', 32.00, 2),
    (2, 1001, 3, 'Jasmine Iced Tea', 12.00, 1),
    (3, 1002, 2, 'Black Pepper Beef Rice', 38.00, 2),
    (4, 1002, 4, 'Fresh Lemonade', 15.00, 1),
    (5, 1003, 1, 'Herb Chicken Rice', 32.00, 2),
    (6, 1003, 3, 'Jasmine Iced Tea', 12.00, 1),
    (7, 1004, 2, 'Black Pepper Beef Rice', 38.00, 1),
    (8, 1004, 3, 'Jasmine Iced Tea', 12.00, 1),
    (9, 1005, 1, 'Herb Chicken Rice', 32.00, 2),
    (10, 1005, 4, 'Fresh Lemonade', 15.00, 1),
    (11, 1006, 2, 'Black Pepper Beef Rice', 38.00, 1),
    (12, 1006, 3, 'Jasmine Iced Tea', 12.00, 1),
    (13, 1007, 5, 'Scallion Noodle Bowl', 26.00, 1),
    (14, 1007, 7, 'Americano', 18.00, 2),
    (15, 1008, 6, 'Spicy Beef Noodles', 36.00, 1),
    (16, 1008, 8, 'Oat Latte', 24.00, 1),
    (17, 1009, 9, 'Classic Lunch Set', 42.00, 1),
    (18, 1009, 11, 'Chrysanthemum Tea', 10.00, 1),
    (19, 1010, 2, 'Black Pepper Beef Rice', 38.00, 1),
    (20, 1010, 3, 'Jasmine Iced Tea', 12.00, 1),
    (21, 1011, 2, 'Black Pepper Beef Rice', 38.00, 1),
    (22, 1012, 9, 'Classic Lunch Set', 42.00, 1),
    (23, 1013, 2, 'Black Pepper Beef Rice', 38.00, 1),
    (24, 1014, 1, 'Herb Chicken Rice', 32.00, 1),
    (25, 1015, 5, 'Scallion Noodle Bowl', 26.00, 2);

INSERT INTO delivery (
    order_id, courier_id, assigned_at, picked_up_at, delivered_at, created_at, updated_at
)
VALUES
    (1001, 3, DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 55 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 42 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 20 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 60 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 20 MINUTE)),
    (1002, 4, DATE_SUB(DATE_SUB(@now, INTERVAL 28 DAY), INTERVAL 50 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 28 DAY), INTERVAL 35 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 28 DAY), INTERVAL 15 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 28 DAY), INTERVAL 55 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 28 DAY), INTERVAL 15 MINUTE)),
    (1003, 3, DATE_SUB(DATE_SUB(@now, INTERVAL 20 DAY), INTERVAL 55 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 20 DAY), INTERVAL 40 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 20 DAY), INTERVAL 18 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 20 DAY), INTERVAL 60 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 20 DAY), INTERVAL 18 MINUTE)),
    (1004, 4, DATE_SUB(DATE_SUB(@now, INTERVAL 18 DAY), INTERVAL 52 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 18 DAY), INTERVAL 38 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 18 DAY), INTERVAL 18 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 18 DAY), INTERVAL 58 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 18 DAY), INTERVAL 18 MINUTE)),
    (1005, 3, DATE_SUB(DATE_SUB(@now, INTERVAL 12 DAY), INTERVAL 55 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 12 DAY), INTERVAL 40 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 12 DAY), INTERVAL 20 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 12 DAY), INTERVAL 60 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 12 DAY), INTERVAL 20 MINUTE)),
    (1006, 3, DATE_SUB(DATE_SUB(@now, INTERVAL 8 DAY), INTERVAL 52 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 8 DAY), INTERVAL 38 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 8 DAY), INTERVAL 18 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 8 DAY), INTERVAL 58 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 8 DAY), INTERVAL 18 MINUTE)),
    (1007, 3, DATE_SUB(DATE_SUB(@now, INTERVAL 14 DAY), INTERVAL 55 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 14 DAY), INTERVAL 42 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 14 DAY), INTERVAL 20 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 14 DAY), INTERVAL 60 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 14 DAY), INTERVAL 20 MINUTE)),
    (1008, 4, DATE_SUB(DATE_SUB(@now, INTERVAL 6 DAY), INTERVAL 62 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 6 DAY), INTERVAL 48 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 6 DAY), INTERVAL 20 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 6 DAY), INTERVAL 68 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 6 DAY), INTERVAL 20 MINUTE)),
    (1009, 3, DATE_SUB(DATE_SUB(@now, INTERVAL 4 DAY), INTERVAL 45 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 4 DAY), INTERVAL 32 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 4 DAY), INTERVAL 20 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 4 DAY), INTERVAL 50 MINUTE), DATE_SUB(DATE_SUB(@now, INTERVAL 4 DAY), INTERVAL 20 MINUTE)),
    (1010, NULL, NULL, NULL, NULL, DATE_SUB(@now, INTERVAL 5 MINUTE), DATE_SUB(@now, INTERVAL 5 MINUTE)),
    (1011, 3, DATE_SUB(@now, INTERVAL 28 MINUTE), DATE_SUB(@now, INTERVAL 12 MINUTE), NULL, DATE_SUB(@now, INTERVAL 35 MINUTE), DATE_SUB(@now, INTERVAL 12 MINUTE));

INSERT INTO review (order_id, rating, comment, created_at)
VALUES
    (1001, 5, 'Hot food arrived quickly and the tea was excellent.', DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 5 MINUTE)),
    (1002, 4, 'Good portions and careful packaging.', DATE_SUB(DATE_SUB(@now, INTERVAL 28 DAY), INTERVAL 4 MINUTE)),
    (1004, 5, 'Reliable lunch option with clear delivery updates.', DATE_SUB(DATE_SUB(@now, INTERVAL 18 DAY), INTERVAL 6 MINUTE)),
    (1005, 4, 'Fresh lemonade and tender chicken.', DATE_SUB(DATE_SUB(@now, INTERVAL 12 DAY), INTERVAL 5 MINUTE)),
    (1007, 5, 'Noodles stayed separate from the sauce.', DATE_SUB(DATE_SUB(@now, INTERVAL 14 DAY), INTERVAL 4 MINUTE)),
    (1009, 4, 'Balanced lunch set and fast handoff.', DATE_SUB(DATE_SUB(@now, INTERVAL 4 DAY), INTERVAL 6 MINUTE));

INSERT INTO review_image (image_id, order_id, image_url, sort_order, created_at)
VALUES
    (1, 1001, 'quickbite-media/reviews/2026/12/order-1001-1.jpg', 0, DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 5 MINUTE)),
    (2, 1001, 'quickbite-media/reviews/2026/12/order-1001-2.jpg', 1, DATE_SUB(DATE_SUB(@now, INTERVAL 29 DAY), INTERVAL 5 MINUTE)),
    (3, 1004, 'quickbite-media/reviews/2026/12/order-1004-1.jpg', 0, DATE_SUB(DATE_SUB(@now, INTERVAL 18 DAY), INTERVAL 6 MINUTE)),
    (4, 1007, 'quickbite-media/reviews/2026/12/order-1007-1.jpg', 0, DATE_SUB(DATE_SUB(@now, INTERVAL 14 DAY), INTERVAL 4 MINUTE)),
    (5, 1009, 'quickbite-media/reviews/2026/12/order-1009-1.jpg', 0, DATE_SUB(DATE_SUB(@now, INTERVAL 4 DAY), INTERVAL 6 MINUTE));
