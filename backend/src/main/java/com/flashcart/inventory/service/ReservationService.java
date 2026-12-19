package com.flashcart.inventory.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
@Transactional
public class ReservationService {
    private final JdbcTemplate db;

    public void hold(long orderId, long vid, int qty) {
        int changed = db.update("""
            UPDATE inventory SET available=available-?, reserved=reserved+?
            WHERE variant_id=? AND available>=? AND reserved::bigint+?<=2147483647
            """,qty,qty,vid,qty,qty);
        if (changed != 1) throw new ResponseStatusException(CONFLICT,"Stock changed");
        db.update("""
            INSERT INTO inventory_reservations(order_id,variant_id,quantity,expires_at)
            SELECT id,?,?,expires_at FROM orders WHERE id=?
            """,vid,qty,orderId);
    }

    // Each scheduler call commits a single order. Other workers skip this row.
    public boolean expireOne() {
        var due = db.queryForList("""
            SELECT id FROM orders WHERE status='PENDING_PAYMENT' AND expires_at<=now()
            ORDER BY expires_at,id LIMIT 1 FOR UPDATE SKIP LOCKED
            """,Long.class);
        if (due.isEmpty()) return false;
        long id = due.get(0);
        var holds = db.queryForList("""
            SELECT variant_id,quantity FROM inventory_reservations
            WHERE order_id=? AND status='HELD' ORDER BY variant_id FOR UPDATE
            """,id);
        for (var h : holds) {
            int qty = ((Number)h.get("quantity")).intValue();
            int count = db.update("""
                UPDATE inventory SET available=available+?,reserved=reserved-?
                WHERE variant_id=? AND reserved>=?
                """,qty,qty,h.get("variant_id"),qty);
            if (count != 1) throw new IllegalStateException("Reservation mismatch for order "+id);
        }
        db.update("""
            UPDATE inventory_reservations SET status='EXPIRED'
            WHERE order_id=? AND status='HELD'
            """,id);
        db.update("UPDATE orders SET status='EXPIRED' WHERE id=?",id);
        return true;
    }
}