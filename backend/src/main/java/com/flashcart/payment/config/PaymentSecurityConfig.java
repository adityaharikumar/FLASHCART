package com.flashcart.payment.config;

import com.flashcart.auth.service.SessionService;
import com.flashcart.security.JwtFilter;
import com.flashcart.security.JwtService;
import com.flashcart.user.repository.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class PaymentSecurityConfig {
    @Bean
    @Order(1)
    SecurityFilterChain paymentChain(HttpSecurity http, JwtService jwt,
            SessionService sessions, UserRepository users) throws Exception {
        return http.securityMatcher("/api/v1/payments/**", "/api/v1/webhooks/razorpay")
            .csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req,res,ex) -> res.setStatus(401))
                .accessDeniedHandler((req,res,ex) -> res.setStatus(403)))
            .authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.POST,"/api/v1/webhooks/razorpay").permitAll()
                .requestMatchers("/api/v1/payments/**").hasRole("CUSTOMER")
                .anyRequest().denyAll())
            .addFilterBefore(new JwtFilter(jwt,sessions,users),UsernamePasswordAuthenticationFilter.class)
            .build();
    }
}