package com.flashcart.cart.service;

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
public class CartService {
    private final JdbcTemplate db;

    // One shared lock protocol for every cart write and checkout, even for an empty cart.
    public void lock(long uid) {
        db.queryForObject("SELECT id FROM users WHERE id=? FOR UPDATE",Long.class,uid);
    }

    public record Line(long variantId, String productName, String label, int quantity,
                       long pricePaise, int available, boolean live) {
        public long getSubtotalPaise() { return Math.multiplyExact(pricePaise, quantity); }
        public boolean isPurchasable() { return live && available >= quantity; }
    }

    public List<Line> lines(long uid, boolean checkout) {
        String sql = """
            SELECT v.id,p.name,v.label,c.quantity,v.price_paise,i.available,
                   (p.status='ACTIVE' AND s.status='APPROVED' AND u.active AND u.role='SELLER')
            FROM cart_items c JOIN product_variants v ON v.id=c.variant_id
            JOIN products p ON p.id=v.product_id JOIN sellers s ON s.id=p.seller_id
            JOIN users u ON u.id=s.user_id JOIN inventory i ON i.variant_id=v.id
            WHERE c.user_id=? ORDER BY v.id
            """;
        if (checkout) sql += " FOR SHARE OF p,s,u,v";
        return db.query(sql,(r,n) -> new Line(r.getLong(1),r.getString(2),r.getString(3),
            r.getInt(4),r.getLong(5),r.getInt(6),r.getBoolean(7)),uid);
    }

    public long total(List<Line> lines) {
        try {
            long amount = 0;
            for (Line line : lines) amount = Math.addExact(amount,line.getSubtotalPaise());
            return amount;
        } catch (ArithmeticException e) {
            throw new ResponseStatusException(CONFLICT,"Amount exceeds supported range");
        }
    }

    public Object view(long uid) {
        var items = lines(uid,false);
        return Map.of("items",items,"totalPaise",total(items),
            "totalItems",items.stream().mapToLong(Line::quantity).sum());
    }

    public Object put(long uid, long vid, int qty, boolean increment) {
        lock(uid);
        var current = db.queryForList("""
            SELECT quantity FROM cart_items WHERE user_id=? AND variant_id=?
            """,Integer.class,uid,vid);
        if (!increment && current.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        int target = qty + (increment && !current.isEmpty() ? current.get(0) : 0);
        if (target > 999) throw new ResponseStatusException(BAD_REQUEST);
        var stock = db.queryForList("""
            SELECT i.available FROM inventory i JOIN product_variants v ON v.id=i.variant_id
            JOIN products p ON p.id=v.product_id JOIN sellers s ON s.id=p.seller_id
            JOIN users u ON u.id=s.user_id WHERE v.id=? AND p.status='ACTIVE'
            AND s.status='APPROVED' AND u.active AND u.role='SELLER'
            """,Integer.class,vid);
        if (stock.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        if (target > stock.get(0)) throw new ResponseStatusException(CONFLICT);
        db.update("""
            INSERT INTO cart_items(user_id,variant_id,quantity) VALUES (?,?,?)
            ON CONFLICT (user_id,variant_id) DO UPDATE SET quantity=excluded.quantity
            """,uid,vid,target);
        return view(uid);
    }

    public void remove(long uid, long vid) {
        lock(uid);
        if (db.update("DELETE FROM cart_items WHERE user_id=? AND variant_id=?",uid,vid)==0)
            throw new ResponseStatusException(NOT_FOUND);
    }

    public void clear(long uid) {
        lock(uid);
        db.update("DELETE FROM cart_items WHERE user_id=?",uid);
    }
}