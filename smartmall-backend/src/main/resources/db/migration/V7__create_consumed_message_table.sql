CREATE TABLE consumed_message (
    event_id VARCHAR(64) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payment_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    consumed_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (event_id),
    CONSTRAINT fk_consumed_message_payment FOREIGN KEY (payment_id) REFERENCES payment (id),
    CONSTRAINT fk_consumed_message_order FOREIGN KEY (order_id) REFERENCES customer_order (id)
);

CREATE INDEX idx_consumed_message_order_id ON consumed_message (order_id);
