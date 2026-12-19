package com.flashcart.security;

import com.flashcart.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AccountDetailsService implements UserDetailsService {
    private final UserRepository users;

    @Override
    public UserDetails loadUserByUsername(String email) {
        var account = users.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid login"));
        return User.withUsername(email).password(account.getPassword())
                .roles(account.getRole().name()).disabled(!account.isActive()).build();
    }
}