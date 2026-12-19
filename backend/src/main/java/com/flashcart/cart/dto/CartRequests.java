package com.flashcart.cart.dto;

import jakarta.validation.constraints.*;

public final class CartRequests {
    private CartRequests() {
    }
    public record Add(@Positive long variantId,@Min(1) @Max(999) int quantity){}
    public record Change(@Min(1) @Max(999) int quantity){}
}
