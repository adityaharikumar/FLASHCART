package com.flashcart.auth.controller;

import com.flashcart.auth.dto.*;
import com.flashcart.auth.service.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.AuthenticationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService auth;
    private final SessionService sessions;

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserView register(@Valid @RequestBody RegisterRequest body) {
        return auth.register(body);
    }

    @PostMapping("/auth/login")
    public Tokens login(@Valid @RequestBody LoginRequest body) {
        return auth.login(body);
    }

    @PostMapping("/auth/refresh")
    public Tokens refresh(@Valid @RequestBody RefreshRequest body) {
        return sessions.rotate(body.refreshToken());
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(Authentication authentication) {
        sessions.close((UUID) authentication.getDetails());
    }

    @GetMapping("/users/me")
    public UserView me(@AuthenticationPrincipal UserView user) {
        return user;
    }

    @GetMapping("/admin/dashboard")
    public String admin() { return "Admin dashboard"; }

    @GetMapping("/seller/dashboard")
    public String seller() { return "Seller dashboard"; }

    @ExceptionHandler(AuthenticationException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public String unauthorized() { return "Invalid credentials or token"; }

    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public String conflict() { return "Data conflict"; }
}