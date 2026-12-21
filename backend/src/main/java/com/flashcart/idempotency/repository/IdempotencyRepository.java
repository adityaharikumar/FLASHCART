package com.flashcart.idempotency.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class IdempotencyRepository {
    private final JdbcTemplate db;

    public int claim(long uid, String op, UUID key, String hash) {
        return db.update("""
                INSERT INTO idempotency_keys(user_id,operation,request_key,request_hash)
                VALUES (?,?,?,?) ON CONFLICT DO NOTHING
                """,uid,op,key,hash);
    }

    public Map<String,Object> load(long uid, String op, UUID key) {
        return db.queryForMap("""
                    SELECT request_hash,response_body::text AS body FROM idempotency_keys
                    WHERE user_id=? AND operation=? AND request_key=?
                    """,uid,op,key);
    }

    public int complete(String json, long uid, String op, UUID key) {
        return db.update("""
                UPDATE idempotency_keys SET response_body=CAST(? AS jsonb)
                WHERE user_id=? AND operation=? AND request_key=?
                """,json,uid,op,key);
    }
}