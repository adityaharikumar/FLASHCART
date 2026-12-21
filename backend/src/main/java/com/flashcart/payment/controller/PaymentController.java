package com.flashcart.payment.controller;

import com.flashcart.payment.dto.*;
import com.flashcart.payment.service.PaymentService;
import com.flashcart.auth.dto.UserView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import java.util.UUID;
import java.util.List;
import com.fasterxml.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PaymentController {
    private final PaymentService service;

    @PostMapping("/payments/create")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse create(@AuthenticationPrincipal UserView me,
            @RequestHeader("Idempotency-Key") UUID key,@Valid @RequestBody CreatePaymentRequest b) {
        return service.create(me.id(),b.orderId(),key);
    }

    @PostMapping("/payments/verify")
    public JsonNode verify(@AuthenticationPrincipal UserView me,
            @RequestHeader("Idempotency-Key") UUID key,@Valid @RequestBody VerifyPaymentRequest b) {
        return service.verify(me.id(),b,key);
    }

    @GetMapping("/payments/my")
    public List<PaymentView> mine(@AuthenticationPrincipal UserView me) { return service.mine(me.id()); }

    @GetMapping("/payments/{id}")
    public PaymentView detail(@AuthenticationPrincipal UserView me,@PathVariable long id) {
        return service.detail(me.id(),id);
    }

    @GetMapping("/admin/payments")
    public List<PaymentView> all() { return service.admin(false); }

    @GetMapping("/admin/payments/failed")
    public List<PaymentView> failed() { return service.admin(true); }

    @PostMapping("/admin/payments/{id}/reconcile")
    public List<String> reconcile(@PathVariable long id) { return service.reconcile(id); }
}