ALTER TABLE orders ADD COLUMN fulfilment VARCHAR(16) NOT NULL DEFAULT 'UNFULFILLED',
    ADD COLUMN tracking_code VARCHAR(80),
    ADD CONSTRAINT valid_fulfilment CHECK (
        fulfilment IN ('UNFULFILLED','PACKED','SHIPPED','DELIVERED')
        AND (fulfilment='UNFULFILLED' OR status='PAID')
        AND (fulfilment NOT IN ('SHIPPED','DELIVERED') OR tracking_code IS NOT NULL)
    );
CREATE INDEX paid_fulfilment_idx ON orders(fulfilment,id DESC) WHERE status='PAID';
