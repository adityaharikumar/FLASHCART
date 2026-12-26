package com.flashcart.fulfilment.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;

public final class OrderFlow {
    private OrderFlow() {}
    public enum Stage { UNFULFILLED, PACKED, SHIPPED, DELIVERED }
    public record Advance(@NotNull Stage stage,
        @Pattern(regexp="[A-Za-z0-9_-]{3,80}") String trackingCode) {}
    public record Cancel(@NotBlank @Size(max=200) String reason) {}
    public record Event(String state, String note, Instant at) {}
    public record Timeline(long orderId, String status, Stage stage,
                           String trackingCode, String refundStatus, List<Event> events) {}
}
