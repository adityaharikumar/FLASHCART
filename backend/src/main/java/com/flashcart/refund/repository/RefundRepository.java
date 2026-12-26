package com.flashcart.refund.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.*;
import com.flashcart.refund.dto.Refund;
import org.springframework.jdbc.core.RowMapper;

@Repository
@RequiredArgsConstructor
public class RefundRepository {
    private final JdbcTemplate db;
    private static final RowMapper<Refund> ROW = (r,i) -> new Refund(r.getLong("order_id"),
        r.getString("payment_ref"),r.getObject("receipt",UUID.class),r.getLong("amount_paise"),
        r.getString("gateway_ref"),r.getString("status"),r.getTimestamp("updated_at").toInstant());

    public void request(long id,String payment,long amount) {
        db.update("""
            INSERT INTO refunds(order_id,payment_ref,receipt,amount_paise) VALUES (?,?,?,?)
            """,id,payment,UUID.randomUUID(),amount);
    }

    public Optional<Refund> find(long id) {
        return db.query("SELECT * FROM refunds WHERE order_id=?",ROW,id).stream().findFirst();
    }

    public List<Refund> open() {
        return db.query("""
            SELECT * FROM refunds WHERE status<>'PROCESSED' ORDER BY updated_at LIMIT 100
            """,ROW);
    }

    public boolean claim(long id) {
        return db.update("""
            UPDATE refunds SET status='SENDING',updated_at=now()
            WHERE order_id=? AND status='REQUESTED'
            """,id)==1;
    }

    public void review(long id) {
        db.update("""
            UPDATE refunds SET status='REVIEW',updated_at=now()
            WHERE order_id=? AND status='SENDING'
            """,id);
    }

    public int save(long id,String ref,String status) {
        return db.update("""
            UPDATE refunds SET gateway_ref=?,status=?,updated_at=now()
            WHERE order_id=? AND (gateway_ref IS NULL OR gateway_ref=?)
              AND status IN ('SENDING','PENDING','REVIEW')
            """,ref,status,id,ref);
    }

    public Optional<Refund> byPayment(String payment) {
        return db.query("SELECT * FROM refunds WHERE payment_ref=?",ROW,payment).stream().findFirst();
    }
}
