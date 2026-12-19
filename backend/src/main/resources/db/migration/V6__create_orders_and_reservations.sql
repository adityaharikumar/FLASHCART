CREATE TABLE orders (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING_PAYMENT'
        CHECK (status IN ('PENDING_PAYMENT','EXPIRED','PAID','CANCELLED')),
    total_paise BIGINT NOT NULL CHECK (total_paise > 0),
    address_snapshot JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT now() + interval '15 minutes'
);

CREATE TABLE order_items (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES orders(id),
    variant_id BIGINT NOT NULL REFERENCES product_variants(id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price_paise BIGINT NOT NULL CHECK (unit_price_paise > 0),
    product_name VARCHAR(120) NOT NULL,
    label VARCHAR(80) NOT NULL,
    UNIQUE (order_id, variant_id, quantity)
);

CREATE TABLE inventory_reservations (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES orders(id),
    variant_id BIGINT NOT NULL REFERENCES inventory(variant_id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    status VARCHAR(12) NOT NULL DEFAULT 'HELD'
        CHECK (status IN ('HELD','EXPIRED','CONSUMED','CANCELLED')),
    expires_at TIMESTAMPTZ NOT NULL,
    UNIQUE (order_id, variant_id),
    FOREIGN KEY (order_id, variant_id, quantity)
        REFERENCES order_items(order_id, variant_id, quantity)
);