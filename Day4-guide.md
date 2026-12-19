# Repaired build

Start with README.md. Skip sections 1 through 4. V8 adds the indexes for this build.

# FlashCart Day 4 | Cart, checkout and stock reservations

**Finish line** — A customer can place a pending order. A second buyer cannot reserve the same last unit. Unpaid stock comes back once after expiry.

## 1. Start from yesterday

Keep Docker Desktop running. Stop the old Spring Boot process with Ctrl+C. Use JDK 21 and the same local PostgreSQL database. Back up the project and any local data you need before applying migrations.

Choose one route.

- **Type it yourself.** Create the files below relative to the folder containing compose.yaml. Keep V1–V4 unchanged. Replace SecurityConfig with the included version and make the one-line CatalogueService edit in section 4.
- **Use the companion ZIP.** Extract to a separate folder. It already includes all changes. Open the folder containing compose.yaml. If the folder name changes, Docker Compose may use a different database volume. Use the original Compose project name with `$env:COMPOSE_PROJECT_NAME='flashcart-day3-fixed'` in both terminals if this was your previous project name. Check with `docker compose ls`.

The Day 3 pom already has the Lombok processor. No dependency changes are needed. Set aside 45 minutes for SQL, 2 hours for cart and addresses, 2 hours for checkout, 1 hour for expiry, and the rest for testing.

## 2. Database migrations

Save each SQL block in its named file. Flyway runs these at startup. Running the same CREATE statements manually first will cause duplicate-table errors. A single cart_items row represents one customer and one variant. Order items preserve prices even if catalogue data changes later. The order owns the expiry clock.

### backend/src/main/resources/db/migration/V5__create_cart_and_addresses.sql

~~~sql
CREATE TABLE cart_items (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    variant_id BIGINT NOT NULL REFERENCES product_variants(id),
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 999),
    UNIQUE (user_id, variant_id)
);

CREATE TABLE addresses (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    full_name VARCHAR(100) NOT NULL,
    phone VARCHAR(10) NOT NULL CHECK (phone ~ '^[0-9]{10}$'),
    address_line VARCHAR(250) NOT NULL,
    city VARCHAR(80) NOT NULL,
    state VARCHAR(80) NOT NULL,
    pincode VARCHAR(6) NOT NULL CHECK (pincode ~ '^[0-9]{6}$')
);
~~~

### backend/src/main/resources/db/migration/V6__create_orders_and_reservations.sql

~~~sql
CREATE TABLE orders (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING_PAYMENT'
        CHECK (status IN ('PENDING_PAYMENT','EXPIRED','PAID','CANCELLED')),
    total_paise BIGINT NOT NULL CHECK (total_paise > 0),
    address_snapshot JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT now() + interval '15 minutes'
);

CREATE TABLE order_items (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES orders(id),
    variant_id BIGINT NOT NULL REFERENCES product_variants(id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price_paise BIGINT NOT NULL CHECK (unit_price_paise > 0),
    product_name VARCHAR(120) NOT NULL,
    label VARCHAR(80) NOT NULL,
    UNIQUE (order_id, variant_id, quantity)
);

CREATE TABLE inventory_reservations (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES orders(id),
    variant_id BIGINT NOT NULL REFERENCES inventory(variant_id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    status VARCHAR(12) NOT NULL DEFAULT 'HELD'
        CHECK (status IN ('HELD','EXPIRED','CONSUMED','CANCELLED')),
    expires_at TIMESTAMPTZ NOT NULL,
    UNIQUE (order_id, variant_id),
    FOREIGN KEY (order_id, variant_id, quantity)
        REFERENCES order_items(order_id, variant_id, quantity)
);
~~~

### backend/src/main/resources/db/migration/V7__checkout_indexes.sql

~~~sql
CREATE INDEX addresses_owner_idx ON addresses(user_id, id DESC);
CREATE INDEX orders_owner_idx ON orders(user_id, id DESC);
CREATE INDEX orders_due_idx ON orders(expires_at, id)
    WHERE status = 'PENDING_PAYMENT';
-- Cart and reservation lookups already use the unique indexes from V5 and V6.
~~~

## 3. Java implementation

Create each file under the package shown. SecurityConfig.java is an existing file. The scheduler runs in a separate bean so each expiry call passes through Spring transaction management.

### backend/src/main/java/com/flashcart/cart/dto/CartRequests.java

~~~java
package com.flashcart.cart.dto;

import jakarta.validation.constraints.*;

public final class CartRequests {
    private CartRequests() {}
    public record Add(@Positive long variantId, @Min(1) @Max(999) int quantity) {}
    public record Change(@Min(1) @Max(999) int quantity) {}
}
~~~

### backend/src/main/java/com/flashcart/address/dto/AddressRequest.java

~~~java
package com.flashcart.address.dto;

import jakarta.validation.constraints.*;

public record AddressRequest(
    @NotBlank @Size(max=100) String fullName,
    @NotBlank @Pattern(regexp="[0-9]{10}") String phone,
    @NotBlank @Size(max=250) String addressLine,
    @NotBlank @Size(max=80) String city,
    @NotBlank @Size(max=80) String state,
    @NotBlank @Pattern(regexp="[0-9]{6}") String pincode
) {}
~~~

### backend/src/main/java/com/flashcart/order/dto/CheckoutRequest.java

~~~java
package com.flashcart.order.dto;

import jakarta.validation.constraints.*;

public record CheckoutRequest(@Positive long addressId) {}
~~~

### backend/src/main/java/com/flashcart/order/entity/OrderStatus.java

~~~java
package com.flashcart.order.entity;



public enum OrderStatus { PENDING_PAYMENT, EXPIRED, PAID, CANCELLED }
~~~

### backend/src/main/java/com/flashcart/address/service/AddressService.java

~~~java
package com.flashcart.address.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import com.flashcart.address.dto.AddressRequest;

@Service
@RequiredArgsConstructor
@Transactional
public class AddressService {
    private final JdbcTemplate db;

    public long create(long uid, AddressRequest a) {
        return db.queryForObject("""
            INSERT INTO addresses(user_id,full_name,phone,address_line,city,state,pincode)
            VALUES (?,?,?,?,?,?,?) RETURNING id
            """, Long.class, uid,a.fullName(),a.phone(),a.addressLine(),a.city(),a.state(),a.pincode());
    }

    public Object list(long uid) {
        return db.queryForList("SELECT * FROM addresses WHERE user_id=? ORDER BY id DESC",uid);
    }

    public void edit(long uid, long id, AddressRequest a) {
        int count = db.update("""
            UPDATE addresses SET full_name=?,phone=?,address_line=?,city=?,state=?,pincode=?
            WHERE user_id=? AND id=?
            """,a.fullName(),a.phone(),a.addressLine(),a.city(),a.state(),a.pincode(),uid,id);
        if (count != 1) throw new ResponseStatusException(NOT_FOUND);
    }

    public void remove(long uid, long id) {
        if (db.update("DELETE FROM addresses WHERE user_id=? AND id=?",uid,id) != 1)
            throw new ResponseStatusException(NOT_FOUND);
    }
}
~~~

### backend/src/main/java/com/flashcart/cart/service/CartService.java

~~~java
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
~~~

### backend/src/main/java/com/flashcart/inventory/service/ReservationService.java

~~~java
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
~~~

### backend/src/main/java/com/flashcart/inventory/scheduler/ReservationExpiryJob.java

~~~java
package com.flashcart.inventory.scheduler;

import com.flashcart.inventory.service.ReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@RequiredArgsConstructor
public class ReservationExpiryJob {
    private final ReservationService reservations;

    @Scheduled(fixedDelay = 60000)
    public void run() {
        for (int i=0; i<100; i++) {
            if (!reservations.expireOne()) break;
        }
    }
}
~~~

### backend/src/main/java/com/flashcart/order/service/CheckoutService.java

~~~java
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
~~~

### backend/src/main/java/com/flashcart/order/service/OrderService.java

~~~java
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
~~~

### backend/src/main/java/com/flashcart/cart/controller/CartController.java

~~~java
package com.flashcart.cart.controller;

import com.flashcart.auth.dto.UserView;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.flashcart.cart.service.CartService;
import com.flashcart.cart.dto.CartRequests.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class CartController {
    private final CartService cart;

    @PostMapping("/cart/items")
    public Object add(@AuthenticationPrincipal UserView me, @Valid @RequestBody Add body) {
        return cart.put(me.id(),body.variantId(),body.quantity(),true);
    }

    @GetMapping("/cart")
    public Object view(@AuthenticationPrincipal UserView me) {
        return cart.view(me.id());
    }

    @PutMapping("/cart/items/{variantId}")
    public Object update(@AuthenticationPrincipal UserView me, @PathVariable long variantId, @Valid @RequestBody Change body) {
        return cart.put(me.id(),variantId,body.quantity(),false);
    }

    @DeleteMapping("/cart/items/{variantId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal UserView me, @PathVariable long variantId) {
        cart.remove(me.id(),variantId);
    }

    @DeleteMapping("/cart")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@AuthenticationPrincipal UserView me) {
        cart.clear(me.id());
    }
}
~~~

### backend/src/main/java/com/flashcart/address/controller/AddressController.java

~~~java
package com.flashcart.address.controller;

import com.flashcart.auth.dto.UserView;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.flashcart.address.dto.AddressRequest;
import com.flashcart.address.service.AddressService;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class AddressController {
    private final AddressService addresses;

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    public long create(@AuthenticationPrincipal UserView me, @Valid @RequestBody AddressRequest a) {
        return addresses.create(me.id(),a);
    }

    @GetMapping("/addresses")
    public Object list(@AuthenticationPrincipal UserView me) {
        return addresses.list(me.id());
    }

    @PutMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void edit(@AuthenticationPrincipal UserView me, @PathVariable long id, @Valid @RequestBody AddressRequest a) {
        addresses.edit(me.id(),id,a);
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal UserView me, @PathVariable long id) {
        addresses.remove(me.id(),id);
    }
}
~~~

### backend/src/main/java/com/flashcart/order/controller/OrderController.java

~~~java
package com.flashcart.order.controller;

import com.flashcart.auth.dto.UserView;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.flashcart.order.service.CheckoutService;
import com.flashcart.order.service.OrderService;
import com.flashcart.order.dto.CheckoutRequest;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class OrderController {
    private final CheckoutService checkout;
    private final OrderService orders;

    @PostMapping("/checkout")
    @ResponseStatus(HttpStatus.CREATED)
    public Object place(@AuthenticationPrincipal UserView me, @Valid @RequestBody CheckoutRequest body) {
        return checkout.checkout(me.id(),body.addressId());
    }

    @GetMapping("/orders")
    public Object list(@AuthenticationPrincipal UserView me) {
        return orders.list(me.id());
    }

    @GetMapping("/orders/{id}")
    public Object detail(@AuthenticationPrincipal UserView me, @PathVariable long id) {
        return orders.detail(me.id(),id);
    }
}
~~~

### backend/src/main/java/com/flashcart/config/SecurityConfig.java

~~~java
package com.flashcart.config;

import com.flashcart.auth.service.SessionService;
import com.flashcart.security.*;
import com.flashcart.user.repository.UserRepository;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder encoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager manager(AccountDetailsService accounts, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(accounts);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtService jwt,
            SessionService sessions, UserRepository users) throws Exception {
        // API accepts explicit bearer headers only. Revisit CSRF if adding cookies.
        return http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req,res,ex) -> res.setStatus(401))
                        .accessDeniedHandler((req,res,ex) -> res.setStatus(403)))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register",
                                "/api/v1/auth/login", "/api/v1/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/products", "/api/v1/products/**",
                                "/api/v1/categories").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/seller-applications").hasRole("CUSTOMER")
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/seller/**").hasRole("SELLER")
                        .requestMatchers("/api/v1/users/me", "/api/v1/auth/logout").authenticated()
                        .requestMatchers("/api/v1/cart", "/api/v1/cart/**",
                                "/api/v1/addresses", "/api/v1/addresses/**",
                                "/api/v1/checkout", "/api/v1/orders", "/api/v1/orders/**")
                                .hasRole("CUSTOMER")
                        .anyRequest().denyAll())
                .addFilterBefore(new JwtFilter(jwt, sessions, users),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
~~~

## 4. Protect the existing seller stock adjustment

In `backend/src/main/java/com/flashcart/product/service/CatalogueService.java`, find the SQL inside adjust(). Replace only the line containing BETWEEN with this one. The rest of the method stays unchanged.

~~~sql
AND v.id=? AND i.available::bigint+? BETWEEN 0 AND (2147483647 - i.reserved)
~~~

The sum of available and reserved must fit an INTEGER when a hold is released. The existing inventory_movements table tracks seller adjustments. Day 4 holds use inventory_reservations and do not change total physical stock.

## 5. Run the application

Terminal 1, from the project root in Windows PowerShell.

~~~powershell
docker compose up -d --wait postgres
.\setup.ps1
~~~

The existing setup script starts PostgreSQL, compiles the backend, supplies a temporary JWT secret if missing and launches Spring Boot. If it prints “Day 3 compiled”, that is the original console label. Wait for Started FlashCartApplication. Leave this terminal running.

Terminal 2, from the same folder.

~~~powershell
Invoke-RestMethod http://localhost:8080/actuator/health
docker compose exec -T postgres psql -U flashcart -d flashcart -c "SELECT version,description,success FROM flyway_schema_history ORDER BY installed_rank;"
.\Test-FlashCart-v2.ps1
~~~

Expect UP, successful V1–V7 and 47 passing Day 2–3 checks. The regression script archives its product. The following exercise creates a separate listing under the most recent approved seller, so run it only on your private local demo database.

## 6. Exercise all 12 new endpoints

Paste the blocks in the same second terminal. The fixture SQL bypasses seller review for one local product, uses an existing approved seller and category from the regression run, and leaves the records for inspection. No account is promoted here.

~~~powershell
$ErrorActionPreference = 'Stop'
$base = 'http://localhost:8080/api/v1'
$tag = [guid]::NewGuid().ToString('N').Substring(0,10)
$seed = @"
WITH p AS (
  INSERT INTO products(seller_id,category_id,name,brand,status)
  SELECT s.id,(SELECT max(id) FROM categories),'Day4 $tag','Pulse','ACTIVE'
  FROM sellers s JOIN users u ON u.id=s.user_id
  WHERE s.status='APPROVED' AND u.active AND u.role='SELLER'
  ORDER BY s.id DESC LIMIT 1 RETURNING id
), v AS (
  INSERT INTO product_variants(product_id,sku,label,price_paise)
  SELECT id,'D4-$tag','Black',99900 FROM p RETURNING id
)
INSERT INTO inventory(variant_id,available) SELECT id,2 FROM v RETURNING variant_id;
"@
$vid = [long]($seed | docker compose exec -T postgres psql -X -Atq -v ON_ERROR_STOP=1 -U flashcart -d flashcart)
if ($LASTEXITCODE -ne 0 -or $vid -lt 1) { throw 'Run the Day 3 regression suite first.' }

function Invoke-DayFour($method,$path,$payload=$null) {
    $options = @{Method=$method; Uri="$base/$path"; Headers=$headers}
    if ($null -ne $payload) {
        $options.ContentType = 'application/json'
        $options.Body = ConvertTo-Json -InputObject $payload
    }
    Invoke-RestMethod @options
}
$headers = @{}
$login = @{email="buyer-$tag@example.com"; password=[guid]::NewGuid().ToString()}
$buyer = Invoke-DayFour POST auth/register ($login + @{firstName='Demo';lastName='Buyer'})
$tokens = Invoke-DayFour POST auth/login $login
$headers = @{Authorization="Bearer $($tokens.accessToken)"}
$addr = @{fullName='Demo Buyer';phone='9000000000';addressLine='12 Demo Street';city='Chennai';state='Tamil Nadu';pincode='600001'}
$aid = Invoke-DayFour POST addresses $addr
$addr.addressLine = '24 Demo Street'
Invoke-DayFour PUT "addresses/$aid" $addr
Invoke-DayFour GET addresses
~~~

The address POST returns a numeric ID. PUT returns 204. Use that ID in checkout. If a token expires, repeat the login and headers lines with empty headers first.

~~~powershell
$line = @{variantId=$vid;quantity=1}
Invoke-DayFour POST cart/items $line
Invoke-DayFour PUT "cart/items/$vid" @{quantity=2}
Invoke-DayFour GET cart | ConvertTo-Json -Depth 6
Invoke-DayFour DELETE "cart/items/$vid"
Invoke-DayFour POST cart/items $line
Invoke-DayFour DELETE cart
Invoke-DayFour POST cart/items @{variantId=$vid;quantity=2}
$order = Invoke-DayFour POST checkout @{addressId=$aid}
$order
$oid = [long]$order.orderId
if ($oid -lt 1 -or $order.totalPaise -ne 199800) { throw 'Unexpected order or total' }
Invoke-DayFour GET orders
Invoke-DayFour GET cart
Invoke-DayFour DELETE "addresses/$aid"
Invoke-DayFour GET "orders/$oid" | ConvertTo-Json -Depth 8
~~~

Expect 201 on checkout, PENDING_PAYMENT and 199800 paise (₹1,998). The cart is empty. The order retains 24 Demo Street after deleting the saved address.

## 7. Verify expiry with SQL

Paste in Terminal 2. The query shows this test order only.

~~~powershell
$show = "SELECT o.id,o.status,r.status AS hold,i.available,i.reserved FROM orders o JOIN inventory_reservations r ON r.order_id=o.id JOIN inventory i ON i.variant_id=r.variant_id WHERE o.id=$oid;"
docker compose exec -T postgres psql -U flashcart -d flashcart -c $show
~~~

Before expiry expect PENDING_PAYMENT, HELD, 0 available and 2 reserved. Wait 15 minutes plus one scheduler interval, or accelerate just this demo order using the following optional local SQL.

~~~powershell
if ($oid -lt 1) { throw 'Missing demo order ID' }
$expire = "WITH changed AS (UPDATE orders SET expires_at=now() WHERE id=$oid AND user_id=$([long]$buyer.id) AND status='PENDING_PAYMENT' RETURNING id) UPDATE inventory_reservations SET expires_at=now() WHERE order_id IN (SELECT id FROM changed);"
docker compose exec -T postgres psql -U flashcart -d flashcart -c $expire
Start-Sleep -Seconds 65
docker compose exec -T postgres psql -U flashcart -d flashcart -c $show
Start-Sleep -Seconds 65
docker compose exec -T postgres psql -U flashcart -d flashcart -c $show
~~~

Both reads should show EXPIRED, EXPIRED, 2 available and 0 reserved. The job processes up to 100 orders per minute. A backlog or stopped server delays release. The order row lock and status condition prevent a second release.

## 8. Checks before committing

All routes below are under /api/v1. Use a fresh CUSTOMER token for each buyer. Yesterday's seller account will receive 403.

| Scenario | Expected |
|---|---|
| Guest GET /cart | 401 |
| Seller GET /orders | 403 |
| POST /cart/items with quantity 0 or 1000 | 400 |
| Add a missing variant or archived listing | 404 |
| Add the same variant twice at quantity 1 | One line with quantity 2 if stock permits |
| PUT /cart/items/{variantId} with quantity 1 | Replaces the old quantity |
| DELETE item or clear cart | 204 |
| POST /addresses with five-digit PIN | 400 |
| Edit or delete a different user's address | 404 |
| Checkout using another buyer's address | 404 |
| Checkout an empty cart with a valid address | 400 |
| Archive a product after adding it, then checkout | 409 and cart preserved |
| Read another buyer's order | 404 |
| Recheck an expired order after two scheduler runs | Stock restored once |
| Delete the saved address | Existing order snapshot unchanged |

**Last-unit race.** Repeat the fixture with a new tag and change the seed quantity from 2 to 1. Give two different customers their own address and put the same variant in both carts before checkout. Send both checkout requests concurrently from separate terminals. Expect one 201 and one 409. Inspect inventory for 0 available and 1 reserved. The losing cart must still contain its item.

**Rollback.** Add two stocked variants to one cart. Have the seller reduce the higher-ID variant to zero after the add. Checkout should return 409. Compare inventory before and after. The lower-ID variant must have no new hold, no order should persist and both cart lines must remain.

**Why the transaction works.** All cart writers lock the same customer row. Checkout reads listing data under shared locks and orders the variants by ID. Each conditional inventory UPDATE rechecks available stock when it gets the row lock. A failed update throws a runtime exception, so Spring rolls back the order, every stock change and the cart deletion together. Keep these operations in the same transaction.

**Boundaries.** The cart limit is 999 per variant. Order history shows the latest 100 orders. Day 4 has no payment capture or retry key. If checkout times out, check order history before retrying. Future payment code must lock the order and check both status and deadline before consuming a hold. No throughput claim follows from these functional checks.

Review your Git diff before committing. Keep credentials and local tokens out of Git. Stop Spring with Ctrl+C and run `docker compose stop` to preserve the database.
