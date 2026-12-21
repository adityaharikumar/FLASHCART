package com.flashcart.payment.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class SettlementRepository {
    private final JdbcTemplate db;

    public List<Long> orderIds(String gateway) {
        return db.queryForList("SELECT order_id FROM payments WHERE gateway_order_id=?",
            Long.class,gateway);
    }

    public Map<String,Object> lockOrder(long oid) {
        return db.queryForMap("SELECT status,total_paise FROM orders WHERE id=? FOR UPDATE",oid);
    }

    public Map<String,Object> lockPayment(long oid) {
        return db.queryForMap("SELECT * FROM payments WHERE order_id=? FOR UPDATE",oid);
    }

    public int recordAttempt(String ref, String state, long oid) {
        return db.update("""
            UPDATE payments SET attempts=attempts || jsonb_build_object(?::text,?::text),
            updated_at=now() WHERE order_id=?
            """,ref,state,oid);
    }

    public int updateStatus(String next, long oid) {
        return db.update("UPDATE payments SET status=? WHERE order_id=?",next,oid);
    }

    public List<Map<String,Object>> lockHolds(long oid) {
        return db.queryForList("""
            SELECT variant_id,quantity FROM inventory_reservations
            WHERE order_id=? AND status='HELD' ORDER BY variant_id FOR UPDATE
            """,oid);
    }

    public Integer lineCount(long oid) {
        return db.queryForObject(
            "SELECT count(*) FROM order_items WHERE order_id=?",Integer.class,oid);
    }

    public int markPaidIfCurrent(long oid) {
        return db.update("""
            UPDATE orders SET status='PAID' WHERE id=? AND status='PENDING_PAYMENT'
            AND expires_at>clock_timestamp()
            """,oid);
    }

    public int consumeStock(int qty, long variantId) {
        return db.update("""
                UPDATE inventory SET reserved=reserved-? WHERE variant_id=? AND reserved>=?
                """,qty,variantId,qty);
    }

    public int consumeHolds(long oid) {
        return db.update("""
            UPDATE inventory_reservations SET status='CONSUMED'
            WHERE order_id=? AND status='HELD'
            """,oid);
    }

    public int capture(String ref, long oid) {
        return db.update("UPDATE payments SET status='CAPTURED',gateway_payment_id=? WHERE order_id=?",ref,oid);
    }

    public int flagReview(long oid) {
        return db.update("UPDATE payments SET status='REVIEW' WHERE order_id=?",oid);
    }
}