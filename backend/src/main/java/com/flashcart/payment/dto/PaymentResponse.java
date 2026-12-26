package com.flashcart.payment.dto;

public record PaymentResponse(long paymentId, long orderId, String keyId,
                              String gatewayOrderId, long amountPaise, String currency) {}