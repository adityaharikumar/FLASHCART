package com.flashcart.payment.dto;

import java.time.Instant;

public record PaymentView(long id, long orderId, String status, long amountPaise,
                          String currency, String gatewayOrderId, String gatewayPaymentId,
                          String receipt, String attempts, Instant updatedAt, boolean payable) {}