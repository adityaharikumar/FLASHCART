CREATE TABLE refunds (
    order_id BIGINT PRIMARY KEY REFERENCES orders(id),
    payment_ref VARCHAR(80) NOT NULL UNIQUE REFERENCES payments(gateway_payment_id),
    receipt UUID NOT NULL UNIQUE,
    amount_paise BIGINT NOT NULL CHECK (amount_paise>0),
    gateway_ref VARCHAR(100) UNIQUE,
    status VARCHAR(16) NOT NULL DEFAULT 'REQUESTED'
        CHECK (status IN ('REQUESTED','SENDING','PENDING','PROCESSED','FAILED','REVIEW')),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX refunds_queue_idx ON refunds(status,updated_at);