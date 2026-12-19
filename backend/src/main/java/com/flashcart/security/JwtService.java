package com.flashcart.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.util.*;

@Service
public class JwtService {
    public static final long TTL = 900;
    private final SecretKey key;

    public JwtService(@Value("${FLASHCART_JWT_SECRET}") String secret) {
        key = Keys.hmacShaKeyFor(Base64.getDecoder().decode(secret));
    }

    public String issue(UUID sessionId) {
        long now = System.currentTimeMillis();
        return Jwts.builder().issuer("flashcart").subject(sessionId.toString())
                .id(UUID.randomUUID().toString()).issuedAt(new Date(now))
                .expiration(new Date(now + TTL * 1000)).signWith(key).compact();
    }

    public UUID verify(String token) {
        String subject = Jwts.parser().verifyWith(key).requireIssuer("flashcart")
                .build().parseSignedClaims(token).getPayload().getSubject();
        return UUID.fromString(subject);
    }
}