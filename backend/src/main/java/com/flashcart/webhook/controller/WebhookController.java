package com.flashcart.webhook.controller;

import com.flashcart.webhook.service.WebhookService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class WebhookController {
    private final WebhookService service;

    @PostMapping("/api/v1/webhooks/razorpay")
    public void receive(@RequestBody byte[] raw,
            @RequestHeader("X-Razorpay-Signature") String signature,
            @RequestHeader("x-razorpay-event-id") String eventId) throws java.io.IOException {
        service.receive(raw,signature,eventId);
    }
}