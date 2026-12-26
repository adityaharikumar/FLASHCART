CREATE TABLE payments (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id BIGINT NOT NULL UNIQUE REFERENCES orders(id),
    receipt VARCHAR(40) NOT NULL UNIQUE,
    gateway_order_id VARCHAR(80) UNIQUE,
    gateway_payment_id VARCHAR(80) UNIQUE,
    amount_paise BIGINT NOT NULL CHECK (amount_paise > 0),
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(24) NOT NULL DEFAULT 'CREATING'
        CHECK (status IN ('CREATING','SENDING','CREATED','AUTHORIZED','FAILED','CAPTURED','REVIEW')),
    attempts JSONB NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX payments_status_idx ON payments(status,id DESC);