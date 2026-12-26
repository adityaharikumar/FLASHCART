CREATE TABLE order_events (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES orders(id),
    state VARCHAR(24) NOT NULL,
    actor_id BIGINT REFERENCES users(id),
    note VARCHAR(200),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX order_events_lookup ON order_events(order_id,id);
-- Snapshot the actual state at migration time, without inventing earlier transitions.
INSERT INTO order_events(order_id,state,note) SELECT id,status,'Existing order' FROM orders;

CREATE FUNCTION record_order_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO order_events(order_id,state,actor_id,note)
    VALUES (NEW.id, CASE WHEN NEW.fulfilment='UNFULFILLED' THEN NEW.status ELSE NEW.fulfilment END,
            nullif(current_setting('flashcart.actor',true),'')::bigint,
            nullif(current_setting('flashcart.note',true),''));
    RETURN NEW;
END;
$$;
CREATE TRIGGER order_created AFTER INSERT ON orders
    FOR EACH ROW EXECUTE FUNCTION record_order_change();
CREATE TRIGGER order_changed AFTER UPDATE OF status,fulfilment ON orders
    FOR EACH ROW WHEN (OLD.status IS DISTINCT FROM NEW.status
        OR OLD.fulfilment IS DISTINCT FROM NEW.fulfilment)
    EXECUTE FUNCTION record_order_change();