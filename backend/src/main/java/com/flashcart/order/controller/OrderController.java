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