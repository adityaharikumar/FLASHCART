package com.flashcart.payment.dto;

import jakarta.validation.constraints.Positive;

public record CreatePaymentRequest(@Positive long orderId) {}
