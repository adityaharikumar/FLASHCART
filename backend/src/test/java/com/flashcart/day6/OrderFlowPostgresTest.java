package com.flashcart.day6;

import com.flashcart.fulfilment.dto.OrderFlow.*;
import com.flashcart.fulfilment.service.FulfilmentService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named="FLASHCART_TEST_DB",matches="local")
class OrderFlowPostgresTest {
    @Autowired JdbcTemplate db;
    @Autowired FulfilmentService service;
    long buyer,admin,variant,order;
    String tag = UUID.randomUUID().toString();

    long id(String sql,Object... args) {
        return db.queryForObject(sql,Long.class,args);
    }

    void seed(boolean paid) {
        String user = "INSERT INTO users(first_name,last_name,email,password,role) VALUES ('Test','Day6',?,'disabled',?) RETURNING id";
        buyer = id(user,"buyer"+tag+"@example.com","CUSTOMER");
        admin = id(user,"admin"+tag+"@example.com","ADMIN");
        long owner = id(user,"seller"+tag+"@example.com","SELLER");
        long shop = id("INSERT INTO sellers(user_id,shop_name,status) VALUES (?,'Test','APPROVED') RETURNING id",owner);
        long category = id("INSERT INTO categories(name) VALUES (?) RETURNING id",tag);
        long product = id("""
            INSERT INTO products(seller_id,category_id,name,brand,status)
            VALUES (?,?,'Demo','Demo','ACTIVE') RETURNING id
            """,shop,category);
        variant = id("""
            INSERT INTO product_variants(product_id,sku,label,price_paise)
            VALUES (?,?,'Black',2500) RETURNING id
            """,product,tag);
        db.update("INSERT INTO inventory VALUES (?,3,?)",variant,paid ? 0 : 2);
        order = id("""
            INSERT INTO orders(user_id,total_paise,address_snapshot,status)
            VALUES (?,5000,'{}',?) RETURNING id
            """,buyer,paid ? "PAID" : "PENDING_PAYMENT");
        db.update("""
            INSERT INTO order_items(order_id,variant_id,quantity,unit_price_paise,product_name,label)
            VALUES (?,?,2,2500,'Demo','Black')
            """,order,variant);
        db.update("""
            INSERT INTO inventory_reservations(order_id,variant_id,quantity,status,expires_at)
            VALUES (?,?,2,?,now()+interval '15 minutes')
            """,order,variant,paid ? "CONSUMED" : "HELD");
        if (paid) db.update("""
            INSERT INTO payments(order_id,receipt,amount_paise,gateway_payment_id,status)
            VALUES (?,?,5000,?,'CAPTURED')
            """,order,tag,"pay_"+tag.replace("-",""));
    }

    @Test void unpaidReplayReleasesOnlyOnce() {
        seed(false);
        service.cancel(buyer,order,new Cancel("Changed mind"));
        var result = service.cancel(buyer,order,new Cancel("Retry"));
        assertEquals("CANCELLED",result.status());
        assertEquals(2,result.events().size());
        assertEquals(5L,id("SELECT available FROM inventory WHERE variant_id=?",variant));
        assertEquals(0L,id("SELECT reserved FROM inventory WHERE variant_id=?",variant));
        assertNull(result.refundStatus());
    }

    @Test void paidReplayQueuesOneRefund() {
        seed(true);
        service.cancel(buyer,order,new Cancel("Changed mind"));
        var result = service.cancel(buyer,order,new Cancel("Retry"));
        assertEquals("REQUESTED",result.refundStatus());
        assertEquals(1L,id("SELECT count(*) FROM refunds WHERE order_id=?",order));
        assertEquals(5L,id("SELECT available FROM inventory WHERE variant_id=?",variant));
    }

    @Test void deliveryPreservesTracking() {
        seed(true);
        service.advance(admin,order,new Advance(Stage.PACKED,null));
        service.advance(admin,order,new Advance(Stage.SHIPPED,"FC-101"));
        service.advance(admin,order,new Advance(Stage.DELIVERED,null));
        var result = service.track(buyer,order);
        assertEquals(Stage.DELIVERED,result.stage());
        assertEquals("FC-101",result.trackingCode());
        assertEquals(4,result.events().size());
    }

    @Test void anotherBuyerCannotCancel() {
        seed(false);
        var e = assertThrows(ResponseStatusException.class,
            () -> service.cancel(buyer+100,order,new Cancel("No")));
        assertEquals(404,e.getStatusCode().value());
    }

    @Test void packedOrderRejectsCancellation() {
        seed(true);
        service.advance(admin,order,new Advance(Stage.PACKED,null));
        var e = assertThrows(ResponseStatusException.class,
            () -> service.cancel(buyer,order,new Cancel("No")));
        assertEquals(409,e.getStatusCode().value());
    }
}
