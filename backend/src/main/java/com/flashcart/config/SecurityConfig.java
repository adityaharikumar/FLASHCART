package com.flashcart.config;

import com.flashcart.auth.service.SessionService;
import com.flashcart.security.*;
import com.flashcart.user.repository.UserRepository;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder encoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager manager(AccountDetailsService accounts, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(accounts);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtService jwt,
            SessionService sessions, UserRepository users) throws Exception {
        // API accepts explicit bearer headers only. Revisit CSRF if adding cookies.
        return http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req,res,ex) -> res.setStatus(401))
                        .accessDeniedHandler((req,res,ex) -> res.setStatus(403)))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register",
                                "/api/v1/auth/login", "/api/v1/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/products", "/api/v1/products/**",
                                "/api/v1/categories").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/seller-applications").hasRole("CUSTOMER")
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/seller/**").hasRole("SELLER")
                        .requestMatchers("/api/v1/users/me", "/api/v1/auth/logout").authenticated()
                        .requestMatchers("/api/v1/cart", "/api/v1/cart/**",
                                "/api/v1/addresses", "/api/v1/addresses/**",
                                "/api/v1/checkout", "/api/v1/orders", "/api/v1/orders/**")
                                .hasRole("CUSTOMER")
                        .anyRequest().denyAll())
                .addFilterBefore(new JwtFilter(jwt, sessions, users),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}