package com.flashcart.payment.dto;

import jakarta.validation.constraints.*;

public record VerifyPaymentRequest(
    @Positive long orderId,
    @NotBlank @Pattern(regexp="order_[a-zA-Z0-9]+") String razorpayOrderId,
    @NotBlank @Pattern(regexp="pay_[a-zA-Z0-9]+") String razorpayPaymentId,
    @NotBlank @Pattern(regexp="[a-fA-F0-9]{64}") String razorpaySignature
) {}