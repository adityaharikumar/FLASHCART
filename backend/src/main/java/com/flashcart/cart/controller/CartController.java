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