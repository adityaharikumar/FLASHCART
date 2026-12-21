CREATE TABLE idempotency_keys (
    user_id BIGINT REFERENCES users(id),
    operation VARCHAR(24),
    request_key UUID,
    request_hash CHAR(64) NOT NULL,
    response_body JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id,operation,request_key)
);