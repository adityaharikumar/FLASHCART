package com.flashcart.auth.dto;

public record Tokens(String accessToken, String refreshToken, long expiresIn) {}