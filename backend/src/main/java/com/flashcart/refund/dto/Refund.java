package com.flashcart.refund.dto;

import java.util.UUID;
import java.time.Instant;

public record Refund(long orderId, String paymentRef, UUID receipt, long amountPaise,
                     String gatewayRef, String status, Instant updatedAt) {}
