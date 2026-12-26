package com.flashcart.payment.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.*;
import com.flashcart.payment.dto.PaymentView;
import org.springframework.jdbc.core.RowMapper;

@Repository
@RequiredArgsConstructor
public class PaymentRepository {
    private static final String SELECT = """
        SELECT p.id,p.order_id,p.status,p.amount_paise,p.currency,p.gateway_order_id,
        p.gateway_payment_id,p.receipt,p.attempts::text AS attempts,p.updated_at,
        (o.status='PENDING_PAYMENT' AND o.expires_at>now()) AS payable
        FROM payments p JOIN orders o ON o.id=p.order_id
        """;

    private final JdbcTemplate db;
    private static final RowMapper<PaymentView> VIEW = (r, i) -> new PaymentView(
        r.getLong("id"), r.getLong("order_id"), r.getString("status"),
        r.getLong("amount_paise"), r.getString("currency"), r.getString("gateway_order_id"),
        r.getString("gateway_payment_id"), r.getString("receipt"), r.getString("attempts"),
        r.getTimestamp("updated_at").toInstant(), r.getBoolean("payable"));

    public List<Map<String,Object>> lockOwnedOrder(long oid, long uid) {
        return db.queryForList("""
                SELECT total_paise,status,expires_at>clock_timestamp() AS valid
                FROM orders WHERE id=? AND user_id=? FOR UPDATE
                """,oid,uid);
    }

    public int insertIfAbsent(long oid, String newReceipt, long total) {
        return db.update("""
                INSERT INTO payments(order_id,receipt,amount_paise) VALUES (?,?,?)
                ON CONFLICT(order_id) DO NOTHING
                """,oid,newReceipt,total);
    }

    public Long idForOrder(long oid) {
        return db.queryForObject("SELECT id FROM payments WHERE order_id=?",Long.class,oid);
    }

    public int claimSend(long id, long oid) {
        return db.update("""
            UPDATE payments SET status='SENDING',updated_at=now()
            WHERE id=? AND status='CREATING' AND EXISTS
            (SELECT 1 FROM orders WHERE id=? AND status='PENDING_PAYMENT' AND expires_at>now())
            """,id,oid);
    }

    public int linkGatewayOrder(String rid, long id) {
        return db.update("""
                UPDATE payments SET gateway_order_id=?,status='CREATED',updated_at=now()
                WHERE id=? AND status='SENDING'
                """,rid,id);
    }

    public List<String> ownedGatewayOrders(long oid, long uid) {
        return db.queryForList("""
            SELECT p.gateway_order_id FROM payments p JOIN orders o ON o.id=p.order_id
            WHERE o.id=? AND o.user_id=? AND p.gateway_order_id IS NOT NULL
            """,String.class,oid,uid);
    }

    public List<PaymentView> findOwned(long uid, long id) {
        return db.query(SELECT+" WHERE o.user_id=? AND p.id=?",VIEW,uid,id);
    }

    public List<PaymentView> history(long uid) {
        return db.query(SELECT+" WHERE o.user_id=? ORDER BY p.id DESC LIMIT 100",VIEW,uid);
    }

    public List<PaymentView> adminHistory(boolean failed) {
        String filter = failed ? " WHERE p.status IN ('FAILED','REVIEW','SENDING')" : "";
        return db.query(SELECT+filter+" ORDER BY p.id DESC LIMIT 100",VIEW);
    }

    public List<PaymentView> findById(long id) {
        return db.query(SELECT+" WHERE p.id=?",VIEW,id);
    }
}