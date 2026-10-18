ALTER TABLE product ADD COLUMN category VARCHAR(40) NOT NULL DEFAULT 'OTHER';
ALTER TABLE product ADD COLUMN brand VARCHAR(80) NOT NULL DEFAULT 'SmartMall';
ALTER TABLE product ADD COLUMN use_cases VARCHAR(255);
ALTER TABLE product ADD COLUMN tags VARCHAR(500);

ALTER TABLE product_sku ADD COLUMN color VARCHAR(40);
ALTER TABLE product_sku ADD COLUMN connection_type VARCHAR(40);
ALTER TABLE product_sku ADD COLUMN switch_type VARCHAR(60);
ALTER TABLE product_sku ADD COLUMN noise_level VARCHAR(30);

UPDATE product
SET category = 'KEYBOARD',
    brand = 'SmartMall',
    use_cases = 'office,coding',
    tags = 'mechanical,hot-swappable,quiet,静音,办公,编程'
WHERE id = 1;

UPDATE product
SET category = 'HEADPHONES',
    brand = 'SmartMall Audio',
    use_cases = 'office,study,commute',
    tags = 'wireless,noise-cancelling,comfortable,无线,降噪,办公,通勤'
WHERE id = 2;

UPDATE product_sku
SET color = 'Brown', connection_type = 'WIRED', switch_type = 'BROWN', noise_level = 'MEDIUM'
WHERE id = 1;
UPDATE product_sku
SET color = 'Black', connection_type = 'WIRED', switch_type = 'SILENT_RED', noise_level = 'LOW'
WHERE id = 2;
UPDATE product_sku
SET color = 'Black', connection_type = 'BLUETOOTH', noise_level = 'LOW'
WHERE id = 3;

INSERT INTO product (id, name, subtitle, description, status, category, brand, use_cases, tags)
VALUES
    (4, 'SmartMall Ergo Quiet Keyboard', 'Ergonomic low-noise keyboard for long office sessions', 'A full-size ergonomic keyboard with a cushioned wrist rest.', 'ON_SALE', 'KEYBOARD', 'SmartMall', 'office,writing', 'quiet,ergonomic,wrist-rest,静音,人体工学,办公'),
    (5, 'SmartMall Mini Wireless Keyboard', 'Compact multi-device keyboard for mobile work', 'A portable 75-key keyboard that switches between three devices.', 'ON_SALE', 'KEYBOARD', 'SmartMall', 'office,travel,study', 'wireless,portable,multi-device,无线,便携,办公'),
    (6, 'SmartMall RGB Gaming Keyboard', 'Fast-response keyboard for competitive games', 'A wired gaming keyboard with RGB lighting and fast linear switches.', 'ON_SALE', 'KEYBOARD', 'SmartMall Gaming', 'gaming', 'gaming,rgb,fast-response,游戏,机械'),
    (7, 'SmartMall Silent Wireless Mouse', 'Quiet mouse for shared workspaces', 'A compact wireless mouse with silent buttons.', 'ON_SALE', 'MOUSE', 'SmartMall', 'office,travel,study', 'quiet,wireless,portable,静音,无线,办公'),
    (8, 'SmartMall Ergo Vertical Mouse', 'Vertical mouse designed for wrist comfort', 'An ergonomic vertical mouse for long working sessions.', 'ON_SALE', 'MOUSE', 'SmartMall', 'office,design', 'ergonomic,wireless,wrist-comfort,人体工学,无线,办公'),
    (9, 'SmartMall Pro Gaming Mouse', 'Lightweight high-DPI mouse for gaming', 'A lightweight gaming mouse with programmable buttons.', 'ON_SALE', 'MOUSE', 'SmartMall Gaming', 'gaming', 'gaming,lightweight,rgb,high-dpi,游戏,轻量'),
    (10, 'SmartMall ANC Earbuds', 'Compact active-noise-cancelling earbuds', 'True wireless earbuds for commuting and focused study.', 'ON_SALE', 'HEADPHONES', 'SmartMall Audio', 'commute,study,sports', 'wireless,noise-cancelling,portable,无线,降噪,便携'),
    (11, 'SmartMall Office Headset', 'Clear calls with a noise-reducing microphone', 'A lightweight headset optimized for meetings and customer calls.', 'ON_SALE', 'HEADPHONES', 'SmartMall Audio', 'office,meeting', 'microphone,lightweight,call,麦克风,办公,会议'),
    (12, 'SmartMall Gaming Headset', 'Immersive headset with detachable microphone', 'A wired surround-sound headset for gaming.', 'ON_SALE', 'HEADPHONES', 'SmartMall Gaming', 'gaming', 'gaming,surround,microphone,rgb,游戏,麦克风'),
    (13, 'SmartMall Aluminum Laptop Stand', 'Adjustable stand for a healthier desk setup', 'A stable aluminum stand suitable for 11 to 16 inch laptops.', 'ON_SALE', 'DESK_ACCESSORY', 'SmartMall Desk', 'office,study', 'ergonomic,adjustable,aluminum,人体工学,办公'),
    (14, 'SmartMall 8-in-1 USB-C Hub', 'One cable for displays, storage and charging', 'An aluminum hub with HDMI, USB, card reader and power delivery.', 'ON_SALE', 'COMPUTER_ACCESSORY', 'SmartMall Connect', 'office,travel,design', 'usb-c,portable,hdmi,power-delivery,便携,办公'),
    (15, 'SmartMall 2K Conference Webcam', 'Sharp video for meetings and online classes', 'A 2K webcam with autofocus and dual microphones.', 'ON_SALE', 'WEBCAM', 'SmartMall Vision', 'office,meeting,study', '2k,autofocus,microphone,会议,办公,网课'),
    (16, 'SmartMall Monitor Light Bar', 'Glare-free desk lighting with adjustable warmth', 'A USB-powered light bar that saves desk space.', 'ON_SALE', 'DESK_ACCESSORY', 'SmartMall Desk', 'office,study,design', 'lighting,eye-care,adjustable,护眼,办公,学习'),
    (17, 'SmartMall Extended Desk Mat', 'A smooth and quiet surface for keyboard and mouse', 'A water-resistant desk mat sized for a full workstation.', 'ON_SALE', 'DESK_ACCESSORY', 'SmartMall Desk', 'office,gaming', 'desk,water-resistant,quiet,桌垫,办公,游戏'),
    (18, 'SmartMall 10000mAh Power Bank', 'Fast charging for work and travel', 'A compact USB-C power bank with battery display.', 'ON_SALE', 'MOBILE_ACCESSORY', 'SmartMall Power', 'travel,commute', 'portable,fast-charge,usb-c,便携,快充,通勤'),
    (19, 'SmartMall Mechanical Number Pad', 'Programmable number pad for data work', 'A hot-swappable number pad for spreadsheets and shortcuts.', 'ON_SALE', 'KEYBOARD', 'SmartMall', 'office,finance,coding', 'mechanical,programmable,hot-swappable,办公,数字键盘'),
    (20, 'SmartMall USB Noise-Cancelling Microphone', 'Clear voice capture for meetings and streaming', 'A USB condenser microphone with hardware mute.', 'ON_SALE', 'MICROPHONE', 'SmartMall Audio', 'meeting,streaming,gaming', 'usb,noise-cancelling,mute,降噪,会议,直播');

INSERT INTO product_sku (id, product_id, sku_code, name, price, status, color, connection_type, switch_type, noise_level)
VALUES
    (6, 4, 'KB-ERGO-GRAY', 'Gray / Scissor Switch', 329.00, 'ACTIVE', 'Gray', 'WIRELESS', 'SCISSOR', 'LOW'),
    (7, 4, 'KB-ERGO-BLACK', 'Black / Scissor Switch', 329.00, 'ACTIVE', 'Black', 'WIRELESS', 'SCISSOR', 'LOW'),
    (8, 5, 'KB-MINI-WHITE', 'White / 75-key', 269.00, 'ACTIVE', 'White', 'BLUETOOTH', 'SCISSOR', 'LOW'),
    (9, 5, 'KB-MINI-PINK', 'Pink / 75-key', 279.00, 'ACTIVE', 'Pink', 'BLUETOOTH', 'SCISSOR', 'LOW'),
    (10, 6, 'KB-GAME-RED', 'Black / Linear Red Switch', 499.00, 'ACTIVE', 'Black', 'WIRED', 'RED', 'MEDIUM'),
    (11, 6, 'KB-GAME-SPEED', 'Black / Speed Silver Switch', 559.00, 'ACTIVE', 'Black', 'WIRED', 'SILVER', 'MEDIUM'),
    (12, 7, 'MS-SILENT-BLACK', 'Black', 129.00, 'ACTIVE', 'Black', 'WIRELESS_2_4G', NULL, 'LOW'),
    (13, 7, 'MS-SILENT-WHITE', 'White', 129.00, 'ACTIVE', 'White', 'BLUETOOTH', NULL, 'LOW'),
    (14, 8, 'MS-VERTICAL-BLACK', 'Black / Right-handed', 239.00, 'ACTIVE', 'Black', 'WIRELESS_2_4G', NULL, 'LOW'),
    (15, 8, 'MS-VERTICAL-GRAY', 'Gray / Right-handed', 249.00, 'ACTIVE', 'Gray', 'BLUETOOTH', NULL, 'LOW'),
    (16, 9, 'MS-GAME-BLACK', 'Black / 68g', 369.00, 'ACTIVE', 'Black', 'WIRELESS_2_4G', NULL, 'MEDIUM'),
    (17, 9, 'MS-GAME-WHITE', 'White / 68g', 379.00, 'ACTIVE', 'White', 'WIRELESS_2_4G', NULL, 'MEDIUM'),
    (18, 10, 'EB-ANC-BLACK', 'Black', 499.00, 'ACTIVE', 'Black', 'BLUETOOTH', NULL, 'LOW'),
    (19, 10, 'EB-ANC-WHITE', 'White', 499.00, 'ACTIVE', 'White', 'BLUETOOTH', NULL, 'LOW'),
    (20, 11, 'HS-OFFICE-USB', 'USB / Mono', 299.00, 'ACTIVE', 'Black', 'USB', NULL, 'LOW'),
    (21, 11, 'HS-OFFICE-BT', 'Bluetooth / Stereo', 429.00, 'ACTIVE', 'Black', 'BLUETOOTH', NULL, 'LOW'),
    (22, 12, 'HS-GAME-BLACK', 'Black / 7.1 Surround', 459.00, 'ACTIVE', 'Black', 'USB', NULL, 'MEDIUM'),
    (23, 12, 'HS-GAME-WHITE', 'White / 7.1 Surround', 469.00, 'ACTIVE', 'White', 'USB', NULL, 'MEDIUM'),
    (24, 13, 'STAND-SILVER', 'Silver', 199.00, 'ACTIVE', 'Silver', NULL, NULL, NULL),
    (25, 13, 'STAND-GRAY', 'Space Gray', 209.00, 'ACTIVE', 'Gray', NULL, NULL, NULL),
    (26, 14, 'HUB-8IN1-GRAY', 'Space Gray', 299.00, 'ACTIVE', 'Gray', 'USB_C', NULL, NULL),
    (27, 14, 'HUB-8IN1-SILVER', 'Silver', 299.00, 'ACTIVE', 'Silver', 'USB_C', NULL, NULL),
    (28, 15, 'CAM-2K-BLACK', 'Black', 359.00, 'ACTIVE', 'Black', 'USB_C', NULL, NULL),
    (29, 15, 'CAM-2K-WHITE', 'White', 369.00, 'ACTIVE', 'White', 'USB_C', NULL, NULL),
    (30, 16, 'LIGHT-BAR-BASIC', 'Basic Controller', 229.00, 'ACTIVE', 'Black', 'USB_C', NULL, NULL),
    (31, 16, 'LIGHT-BAR-REMOTE', 'Wireless Controller', 299.00, 'ACTIVE', 'Black', 'USB_C', NULL, NULL),
    (32, 17, 'MAT-BLACK-L', 'Black / 900x400mm', 99.00, 'ACTIVE', 'Black', NULL, NULL, 'LOW'),
    (33, 17, 'MAT-GRAY-L', 'Gray / 900x400mm', 109.00, 'ACTIVE', 'Gray', NULL, NULL, 'LOW'),
    (34, 18, 'POWER-10K-BLACK', 'Black / 22.5W', 169.00, 'ACTIVE', 'Black', 'USB_C', NULL, NULL),
    (35, 18, 'POWER-10K-WHITE', 'White / 22.5W', 169.00, 'ACTIVE', 'White', 'USB_C', NULL, NULL),
    (36, 19, 'PAD-BROWN', 'Brown Switch', 189.00, 'ACTIVE', 'Black', 'USB_C', 'BROWN', 'MEDIUM'),
    (37, 19, 'PAD-SILENT', 'Silent Red Switch', 209.00, 'ACTIVE', 'Black', 'USB_C', 'SILENT_RED', 'LOW'),
    (38, 20, 'MIC-USB-BLACK', 'Black / Desk Stand', 399.00, 'ACTIVE', 'Black', 'USB', NULL, 'LOW'),
    (39, 20, 'MIC-USB-WHITE', 'White / Desk Stand', 399.00, 'ACTIVE', 'White', 'USB', NULL, 'LOW');

INSERT INTO inventory (sku_id, available_quantity)
VALUES
    (6, 28), (7, 16), (8, 35), (9, 12), (10, 9), (11, 4),
    (12, 50), (13, 31), (14, 18), (15, 10), (16, 7), (17, 0),
    (18, 26), (19, 19), (20, 22), (21, 8), (22, 13), (23, 6),
    (24, 30), (25, 14), (26, 17), (27, 11), (28, 20), (29, 9),
    (30, 24), (31, 15), (32, 40), (33, 21), (34, 33), (35, 25),
    (36, 18), (37, 12), (38, 10), (39, 5);

CREATE INDEX idx_product_category_status ON product (category, status);
CREATE INDEX idx_product_sku_price_status ON product_sku (price, status);
