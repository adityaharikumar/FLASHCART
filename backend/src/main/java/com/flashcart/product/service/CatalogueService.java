package com.flashcart.product.service;

import com.flashcart.product.dto.Requests.*;
import com.flashcart.product.entity.ProductStatus;
import com.flashcart.seller.entity.*;
import com.flashcart.seller.repository.SellerRepository;
import com.flashcart.user.entity.Role;
import com.flashcart.user.repository.UserRepository;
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
public class CatalogueService {
    private final JdbcTemplate db;
    private final UserRepository users;
    private final SellerRepository sellers;

    private void requireRow(int count) {
        if (count != 1) throw new ResponseStatusException(NOT_FOUND);
    }

    public long apply(long uid, Shop body) {
        var user = users.findById(uid).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (user.getRole() != Role.CUSTOMER) throw new ResponseStatusException(FORBIDDEN);
        if (sellers.findByUser_Id(uid).isPresent()) throw new ResponseStatusException(CONFLICT);
        Seller seller = new Seller();
        seller.setUser(user);
        seller.setShopName(body.shopName().strip());
        return sellers.saveAndFlush(seller).getId();
    }

    public void decideSeller(long id, SellerStatus next) {
        var rows = db.queryForList("SELECT status FROM sellers WHERE id=? FOR UPDATE", String.class, id);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        String current = rows.get(0);
        boolean allowed = switch (next) {
            case APPROVED -> current.equals("PENDING") || current.equals("SUSPENDED");
            case REJECTED -> current.equals("PENDING");
            case SUSPENDED -> current.equals("APPROVED");
            default -> false;
        };
        if (!allowed) throw new ResponseStatusException(CONFLICT);
        var seller = sellers.findById(id).orElseThrow();
        seller.setStatus(next);
        if (next == SellerStatus.APPROVED) {
            var account = seller.getUser();
            if (account.getRole() == Role.ADMIN) throw new ResponseStatusException(CONFLICT);
            account.setRole(Role.SELLER);
        }
    }

    private long shop(long uid) {
        var ids = db.queryForList("""
            SELECT id FROM sellers WHERE user_id=? AND status='APPROVED' FOR SHARE
            """, Long.class, uid);
        if (ids.isEmpty()) throw new ResponseStatusException(FORBIDDEN);
        return ids.get(0);
    }

    private void own(long uid, long pid) {
        var ids = db.queryForList("""
            SELECT id FROM products WHERE id=? AND seller_id=?
            AND status <> 'ARCHIVED' FOR UPDATE
            """, Long.class, pid, shop(uid));
        if (ids.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
    }

    public long category(Category body) {
        return db.queryForObject("INSERT INTO categories(name) VALUES (?) RETURNING id",
                Long.class, body.name().strip());
    }

    public void rename(long id, Category body) {
        requireRow(db.update("UPDATE categories SET name=? WHERE id=?", body.name().strip(), id));
    }

    public long create(long uid, Listing body) {
        return db.queryForObject("""
            INSERT INTO products(seller_id,category_id,name,brand) VALUES (?,?,?,?) RETURNING id
            """, Long.class, shop(uid), body.categoryId(), body.name().strip(), body.brand().strip());
    }

    public void edit(long uid, long pid, Listing body) {
        own(uid, pid);
        db.update("""
            UPDATE products SET category_id=?,name=?,brand=?,status='PENDING_APPROVAL' WHERE id=?
            """, body.categoryId(), body.name().strip(), body.brand().strip(), pid);
    }

    public void archive(long uid, long pid) {
        own(uid, pid);
        db.update("UPDATE products SET status='ARCHIVED' WHERE id=?", pid);
    }

    private void reviewAgain(long pid) {
        db.update("UPDATE products SET status='PENDING_APPROVAL' WHERE id=?", pid);
    }

    public long variant(long uid, long pid, Variant body) {
        own(uid, pid);
        long vid = db.queryForObject("""
            INSERT INTO product_variants(product_id,sku,label,price_paise)
            VALUES (?,?,?,?) RETURNING id
            """, Long.class, pid, body.sku(), body.label().strip(), body.pricePaise());
        db.update("INSERT INTO inventory(variant_id) VALUES (?)", vid);
        reviewAgain(pid);
        return vid;
    }

    public void photo(long uid, long pid, Photo body) {
        own(uid, pid);
        db.update("INSERT INTO product_images(product_id,url) VALUES (?,?)", pid, body.url());
        reviewAgain(pid);
    }

    public void adjust(long uid, long pid, long vid, int delta) {
        if (delta == 0) throw new ResponseStatusException(BAD_REQUEST);
        own(uid, pid);
        int changed = db.update("""
            UPDATE inventory i SET available=i.available+?
            FROM product_variants v WHERE v.id=i.variant_id AND v.product_id=?
            AND v.id=? AND i.available::bigint+? BETWEEN 0 AND (2147483647 - i.reserved)
            """, delta, pid, vid, delta);
        if (changed != 1) throw new ResponseStatusException(CONFLICT);
        db.update("INSERT INTO inventory_movements(variant_id,delta,actor_id) VALUES (?,?,?)",
                vid, delta, uid);
    }

    public void decideProduct(long pid, ProductStatus next) {
        if (next != ProductStatus.ACTIVE && next != ProductStatus.REJECTED)
            throw new ResponseStatusException(BAD_REQUEST);
        int changed = db.update("""
            UPDATE products p SET status=? WHERE p.id=? AND p.status='PENDING_APPROVAL'
            AND EXISTS (SELECT 1 FROM sellers s WHERE s.id=p.seller_id AND s.status='APPROVED')
            AND (?='REJECTED' OR EXISTS (SELECT 1 FROM product_variants v WHERE v.product_id=p.id))
            """, next.name(), pid, next.name());
        if (changed != 1) throw new ResponseStatusException(CONFLICT);
    }

    public List<Map<String,Object>> mine(long uid) {
        return db.queryForList("SELECT * FROM products WHERE seller_id=? ORDER BY id DESC LIMIT 100", shop(uid));
    }

    private static final String LIVE = """
        FROM products p JOIN sellers s ON s.id=p.seller_id
        JOIN users u ON u.id=s.user_id
        WHERE p.status='ACTIVE' AND s.status='APPROVED' AND u.active AND u.role='SELLER'
        """;

    @Transactional(readOnly=true)
    public List<Map<String,Object>> search(String q, String brand, Long category,
            long min, long max, String sort, int page, int size) {
        if (page<0 || page>10000 || size<1 || size>50 || min<0 || max<min || q.length()>120)
            throw new ResponseStatusException(BAD_REQUEST);
        String order = switch (sort) {
            case "cheap" -> "price_paise ASC, p.id DESC";
            case "expensive" -> "price_paise DESC, p.id DESC";
            case "new" -> "p.id DESC";
            default -> throw new ResponseStatusException(BAD_REQUEST);
        };
        var sql = new StringBuilder("""
            SELECT p.id,p.name,p.brand,p.category_id,s.shop_name,prices.price_paise,
              (SELECT url FROM product_images WHERE product_id=p.id ORDER BY id LIMIT 1) AS image
            FROM products p
            JOIN sellers s ON s.id=p.seller_id JOIN users u ON u.id=s.user_id
            JOIN (SELECT product_id, MIN(price_paise) AS price_paise FROM product_variants
                  WHERE price_paise BETWEEN ? AND ? GROUP BY product_id) prices ON prices.product_id=p.id
            WHERE p.status='ACTIVE' AND s.status='APPROVED' AND u.active AND u.role='SELLER'
            """);
        List<Object> args = new ArrayList<>();
        args.add(min);
        args.add(max);
        if (!q.isBlank()) {
            sql.append(" AND strpos(lower(p.name),lower(?))>0");
            args.add(q.strip());
        }
        if (!brand.isBlank()) {
            sql.append(" AND lower(p.brand)=lower(?)");
            args.add(brand.strip());
        }
        if (category != null) {
            sql.append(" AND p.category_id=?");
            args.add(category);
        }
        sql.append(" ORDER BY ").append(order).append(" LIMIT ? OFFSET ?");
        args.add(size);
        args.add(page*size);
        return db.queryForList(sql.toString(), args.toArray());
    }

    @Transactional(readOnly=true)
    public Map<String,Object> detail(long id) {
        var rows = db.queryForList("SELECT p.*,s.shop_name " + LIVE + " AND p.id=?", id);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        var row = rows.get(0);
        row.put("variants", db.queryForList("""
            SELECT v.id,v.sku,v.label,v.price_paise,i.available
            FROM product_variants v JOIN inventory i ON v.id=i.variant_id
            WHERE v.product_id=? ORDER BY v.id
            """, id));
        row.put("images", db.queryForList(
                "SELECT url FROM product_images WHERE product_id=? ORDER BY id", String.class, id));
        return row;
    }
}