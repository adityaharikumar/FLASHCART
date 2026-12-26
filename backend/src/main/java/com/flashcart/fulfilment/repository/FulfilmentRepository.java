package com.flashcart.fulfilment.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.*;
import com.flashcart.fulfilment.dto.OrderFlow.*;

@Repository
@RequiredArgsConstructor
public class FulfilmentRepository {
    private final JdbcTemplate db;
    public record Order(long id, long owner, String status, Stage stage,
                        String tracking, long total, boolean expired) {}
    public record Charge(String status, String reference, long amount) {}
    public record Stock(long variant, int quantity) {}

    public Optional<Order> lock(long id) {
        return db.query("""
            SELECT id,user_id,status,fulfilment,tracking_code,total_paise,expires_at<=clock_timestamp()
            FROM orders WHERE id=? FOR UPDATE
            """,(r,i) -> new Order(r.getLong(1),r.getLong(2),r.getString(3),
            Stage.valueOf(r.getString(4)),r.getString(5),r.getLong(6),r.getBoolean(7)),id)
            .stream().findFirst();
    }

    public Optional<Charge> charge(long id) {
        return db.query("""
            SELECT status,gateway_payment_id,amount_paise FROM payments WHERE order_id=? FOR UPDATE
            """,(r,i) -> new Charge(r.getString(1),r.getString(2),r.getLong(3)),id).stream().findFirst();
    }

    public void audit(long actor,String note) {
        db.queryForMap("""
            SELECT set_config('flashcart.actor',?,true) AS actor,
                   set_config('flashcart.note',?,true) AS note
            """,Long.toString(actor),note);
    }

    public void advance(long id,Stage stage,String tracking) {
        db.update("UPDATE orders SET fulfilment=?,tracking_code=COALESCE(?,tracking_code) WHERE id=?",
            stage.name(),tracking,id);
    }

    public List<Stock> lockStock(long id,String state) {
        return db.query("""
            SELECT variant_id,quantity FROM inventory_reservations
            WHERE order_id=? AND status=? ORDER BY variant_id FOR UPDATE
            """,(r,i) -> new Stock(r.getLong(1),r.getInt(2)),id,state);
    }

    public int itemCount(long id) {
        return db.queryForObject("SELECT count(*) FROM order_items WHERE order_id=?",Integer.class,id);
    }

    public int release(Stock stock,int held) {
        return db.update("""
            UPDATE inventory SET available=available+?,reserved=reserved-?
            WHERE variant_id=? AND reserved>=?
            AND available::bigint+reserved+?-?<=2147483647
            """,stock.quantity(),held,stock.variant(),held,stock.quantity(),held);
    }

    public void cancel(long id,String state) {
        db.update("""
            UPDATE inventory_reservations SET status='CANCELLED'
            WHERE order_id=? AND status=?
            """,id,state);
        db.update("UPDATE orders SET status='CANCELLED' WHERE id=?",id);
    }

    public List<Event> events(long id) {
        return db.query("""
            SELECT state,note,occurred_at FROM order_events WHERE order_id=? ORDER BY id
            """,(r,i) -> new Event(r.getString(1),r.getString(2),r.getTimestamp(3).toInstant()),id);
    }

    public List<Long> queue(Stage stage) {
        return db.queryForList("""
            SELECT id FROM orders WHERE status='PAID' AND fulfilment=? ORDER BY id DESC LIMIT 100
            """,Long.class,stage.name());
    }
}
