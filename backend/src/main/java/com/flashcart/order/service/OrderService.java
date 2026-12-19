package com.flashcart.order.service;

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
public class OrderService {
    private final JdbcTemplate db;

    public Object list(long uid) {
        return db.queryForList("""
            SELECT id,status,total_paise,created_at,expires_at
            FROM orders WHERE user_id=? ORDER BY id DESC LIMIT 100
            """,uid);
    }

    public Object detail(long uid, long id) {
        var rows = db.queryForList("""
            SELECT id,status,total_paise,created_at,expires_at,address_snapshot::text AS address
            FROM orders WHERE user_id=? AND id=?
            """,uid,id);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        var row = rows.get(0);
        try {
            row.put("address",mapper.readTree((String)row.get("address")));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        row.put("items",db.queryForList("""
            SELECT variant_id,product_name,label,quantity,unit_price_paise
            FROM order_items WHERE order_id=? ORDER BY variant_id
            """,id));
        return row;
    }

    private final com.fasterxml.jackson.databind.ObjectMapper mapper;
}