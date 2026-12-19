package com.flashcart.product.dto;

import jakarta.validation.constraints.*;

public final class Requests {
    private Requests() {}

    public record Shop(@NotBlank @Size(max=100) String shopName) {}
    public record Category(@NotBlank @Size(max=80) String name) {}
    public record Listing(@Positive long categoryId,
                          @NotBlank @Size(max=120) String name,
                          @NotBlank @Size(max=80) String brand) {}
    public record Variant(@NotBlank @Pattern(regexp="[A-Z0-9_-]{1,50}") String sku,
                          @NotBlank @Size(max=80) String label,
                          @Positive long pricePaise) {}
    public record Photo(@NotBlank @Size(max=500) @Pattern(regexp="https://.+") String url) {}
    public record Stock(@Min(-1000000) @Max(1000000) int delta) {}
}