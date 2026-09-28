INSERT INTO product (id, name, subtitle, description, status)
VALUES
    (1, 'SmartMall Mechanical Keyboard', 'Hot-swappable keyboard for coding', 'A compact mechanical keyboard with quiet switch options.', 'ON_SALE'),
    (2, 'SmartMall Wireless Headphones', 'Comfortable headphones for work and study', 'Wireless over-ear headphones with active noise cancellation.', 'ON_SALE'),
    (3, 'SmartMall Test Product', 'An offline product used for status filtering', 'This product must not appear in public product queries.', 'OFF_SHELF');

INSERT INTO product_sku (id, product_id, sku_code, name, price, status)
VALUES
    (1, 1, 'KB-87-BROWN', '87-key / Brown Switch', 399.00, 'ACTIVE'),
    (2, 1, 'KB-87-SILENT', '87-key / Silent Red Switch', 459.00, 'ACTIVE'),
    (3, 2, 'HP-BLACK', 'Black', 699.00, 'ACTIVE'),
    (4, 2, 'HP-WHITE', 'White', 699.00, 'INACTIVE'),
    (5, 3, 'TEST-OFFLINE', 'Offline SKU', 1.00, 'ACTIVE');
