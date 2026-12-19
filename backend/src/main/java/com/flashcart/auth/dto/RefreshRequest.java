package com.flashcart.auth.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotNull;

public record RefreshRequest (
    @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{43}") String refreshToken
){}