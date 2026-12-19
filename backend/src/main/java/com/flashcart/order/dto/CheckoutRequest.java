package com.flashcart.order.dto;

import jakarta.validation.constraints.*;
public record CheckoutRequest(@Positive long addressId) {
    
}
