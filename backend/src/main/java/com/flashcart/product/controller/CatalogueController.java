package com.flashcart.product.controller;

import com.flashcart.auth.dto.UserView;
import com.flashcart.product.dto.Requests.*;
import com.flashcart.product.entity.ProductStatus;
import com.flashcart.product.service.CatalogueService;
import com.flashcart.seller.entity.SellerStatus;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CatalogueController {
    private final CatalogueService service;
    private final JdbcTemplate db;

    @PostMapping("/seller-applications")
    public long apply(@AuthenticationPrincipal UserView me, @Valid @RequestBody Shop body) {
        return service.apply(me.id(), body);
    }

    @GetMapping("/admin/sellers")
    public Object sellers() {
        return db.queryForList("SELECT id,shop_name,status FROM sellers ORDER BY id DESC LIMIT 100");
    }

    @PatchMapping("/admin/sellers/{id}")
    public void seller(@PathVariable long id, @RequestParam SellerStatus status) {
        service.decideSeller(id, status);
    }

    @GetMapping("/categories")
    public Object categories() {
        return db.queryForList("SELECT id,name FROM categories ORDER BY name");
    }

    @PostMapping("/admin/categories")
    public long category(@Valid @RequestBody Category body) {
        return service.category(body);
    }

    @PutMapping("/admin/categories/{id}")
    public void rename(@PathVariable long id, @Valid @RequestBody Category body) {
        service.rename(id, body);
    }

    @GetMapping("/seller/products")
    public Object mine(@AuthenticationPrincipal UserView me) {
        return service.mine(me.id());
    }

    @PostMapping("/seller/products")
    public long create(@AuthenticationPrincipal UserView me, @Valid @RequestBody Listing body) {
        return service.create(me.id(), body);
    }

    @PutMapping("/seller/products/{id}")
    public void edit(@AuthenticationPrincipal UserView me, @PathVariable long id,
                     @Valid @RequestBody Listing body) {
        service.edit(me.id(), id, body);
    }

    @DeleteMapping("/seller/products/{id}")
    public void archive(@AuthenticationPrincipal UserView me, @PathVariable long id) {
        service.archive(me.id(), id);
    }

    @PostMapping("/seller/products/{id}/variants")
    public long variant(@AuthenticationPrincipal UserView me, @PathVariable long id,
                        @Valid @RequestBody Variant body) {
        return service.variant(me.id(), id, body);
    }

    @PostMapping("/seller/products/{id}/images")
    public void photo(@AuthenticationPrincipal UserView me, @PathVariable long id,
                      @Valid @RequestBody Photo body) {
        service.photo(me.id(), id, body);
    }

    @PostMapping("/seller/products/{id}/stock/{vid}")
    public void stock(@AuthenticationPrincipal UserView me, @PathVariable long id,
                      @PathVariable long vid, @Valid @RequestBody Stock body) {
        service.adjust(me.id(), id, vid, body.delta());
    }

    @GetMapping("/admin/products")
    public Object review() {
        return db.queryForList("SELECT * FROM products ORDER BY id DESC LIMIT 100");
    }

    @GetMapping("/admin/inventory")
    public Object inventory() {
        return db.queryForList("""
            SELECT v.product_id,v.sku,i.* FROM inventory i
            JOIN product_variants v ON v.id=i.variant_id ORDER BY i.variant_id DESC LIMIT 100
            """);
    }

    @PatchMapping("/admin/products/{id}")
    public void approve(@PathVariable long id, @RequestParam ProductStatus status) {
        service.decideProduct(id, status);
    }

    @GetMapping("/products")
    public Object products(@RequestParam(defaultValue="") String q,
            @RequestParam(defaultValue="") String brand,
            @RequestParam(required=false) Long category,
            @RequestParam(defaultValue="0") long min,
            @RequestParam(defaultValue="9223372036854775807") long max,
            @RequestParam(defaultValue="new") String sort,
            @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        return service.search(q, brand, category, min, max, sort, page, size);
    }

    @GetMapping("/products/{id}")
    public Object detail(@PathVariable long id) {
        return service.detail(id);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public String conflict() { return "Check duplicate values or invalid references"; }
}