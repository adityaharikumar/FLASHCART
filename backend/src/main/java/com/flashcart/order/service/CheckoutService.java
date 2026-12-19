package com.flashcart.order.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import com.flashcart.cart.service.CartService;
import com.flashcart.inventory.service.ReservationService;
import com.flashcart.order.entity.OrderStatus;

@Service
@RequiredArgsConstructor
@Transactional
public class CheckoutService {
    private final JdbcTemplate db;
    private final CartService cart;
    private final ReservationService reservations;

    public Object checkout(long uid, long addressId) {
        cart.lock(uid);
        var addresses = db.queryForList("""
            SELECT (to_jsonb(a) - 'id' - 'user_id')::text
            FROM addresses a WHERE a.id=? AND a.user_id=? FOR SHARE
            """,String.class,addressId,uid);
        if (addresses.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        var lines = cart.lines(uid,true);
        if (lines.isEmpty()) throw new ResponseStatusException(BAD_REQUEST,"Empty cart");
        if (lines.stream().anyMatch(line -> !line.live()))
            throw new ResponseStatusException(CONFLICT,"Listing unavailable");
        long total = cart.total(lines);
        var order = db.queryForMap("""
            INSERT INTO orders(user_id,total_paise,address_snapshot)
            VALUES (?,?,CAST(? AS jsonb)) RETURNING id,expires_at
            """,uid,total,addresses.get(0));
        long id = ((Number)order.get("id")).longValue();
        for (var line : lines) {
            db.update("""
                INSERT INTO order_items(order_id,variant_id,quantity,unit_price_paise,product_name,label)
                VALUES (?,?,?,?,?,?)
                """,id,line.variantId(),line.quantity(),line.pricePaise(),line.productName(),line.label());
            reservations.hold(id,line.variantId(),line.quantity());
        }
        cart.clear(uid);
        return Map.of("orderId",id,"status",OrderStatus.PENDING_PAYMENT,
            "totalPaise",total,"expiresAt",order.get("expires_at"));
    }
}