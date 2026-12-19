package com.flashcart.auth.service;

import com.flashcart.auth.dto.*;
import com.flashcart.user.entity.*;
import com.flashcart.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuthenticationManager manager;
    private final SessionService sessions;

    private String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private void checkLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }

    public UserView register(RegisterRequest request) {
        checkLength(request.password());
        String email = normalize(request.email());
        if (users.existsByEmail(email))
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        User user = User.builder()
                .firstName(request.firstName().strip())
                .lastName(request.lastName().strip())
                .email(email)
                .password(encoder.encode(request.password()))
                .role(Role.CUSTOMER).build();
        return UserView.of(users.saveAndFlush(user));
    }

    public Tokens login(LoginRequest request) {
        checkLength(request.password());
        String email = normalize(request.email());
        manager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));
        var user = users.findByEmail(email).orElseThrow(() -> new BadCredentialsException("Login failed"));
        return sessions.open(user.getId());
    }
}