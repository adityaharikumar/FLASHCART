package com.flashcart.refund.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import com.flashcart.refund.dto.Refund;
import com.flashcart.refund.service.RefundService;

@RestController
@RequestMapping("/api/v1/admin/refunds")
@RequiredArgsConstructor
public class RefundController {
    private final RefundService service;

    @GetMapping
    public List<Refund> open() { return service.open(); }

    @GetMapping("/{orderId}")
    public Refund detail(@PathVariable long orderId) { return service.get(orderId); }

    @PostMapping("/{orderId}/submit")
    public Refund submit(@PathVariable long orderId) { return service.submit(orderId); }

    @PostMapping("/{orderId}/reconcile")
    public Refund reconcile(@PathVariable long orderId,
            @RequestParam(required=false) String refundId) {
        return service.reconcile(orderId,refundId);
    }
}
