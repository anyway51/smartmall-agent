ALTER TABLE customer_order ADD COLUMN idempotency_key VARCHAR(100);
ALTER TABLE customer_order ADD COLUMN request_hash CHAR(64);

CREATE UNIQUE INDEX uk_customer_order_user_idempotency
    ON customer_order (user_id, idempotency_key);
