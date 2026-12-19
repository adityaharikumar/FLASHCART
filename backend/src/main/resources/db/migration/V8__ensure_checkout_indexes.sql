CREATE INDEX IF NOT EXISTS addresses_owner_idx ON addresses(user_id, id DESC);
CREATE INDEX IF NOT EXISTS orders_owner_idx ON orders(user_id, id DESC);
CREATE INDEX IF NOT EXISTS orders_due_idx ON orders(expires_at, id)
    WHERE status = 'PENDING_PAYMENT';
-- Cart and reservation lookups already use the unique indexes from V5 and V6.
