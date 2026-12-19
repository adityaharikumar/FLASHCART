package com.flashcart.auth.service;

import com.flashcart.auth.dto.Tokens;
import com.flashcart.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.authentication.BadCredentialsException;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SessionService {
    private final JdbcTemplate db;
    private final JwtService jwt;
    private final SecureRandom random = new SecureRandom();

    private String hash(String token) {
        try {
            byte[] bytes = token.getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public Tokens open(long userId) {
        UUID id = UUID.randomUUID();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("""
            INSERT INTO auth_sessions(id,user_id,refresh_hash,expires_at)
            VALUES (?,?,?,now() + interval '7 days')
            """, id, userId, hash(refresh));
        return new Tokens(jwt.issue(id), refresh, JwtService.TTL);
    }

    // Only one concurrent request can consume this token.
    @Transactional
    public Tokens rotate(String refresh) {
        var ids = db.queryForList("""
            DELETE FROM auth_sessions s USING users u
            WHERE s.user_id=u.id AND u.active AND s.refresh_hash=?
            AND s.expires_at > now() RETURNING s.user_id
            """, Long.class, hash(refresh));
        if (ids.isEmpty()) throw new BadCredentialsException("Invalid refresh token");
        return open(ids.get(0));
    }

    public Optional<Long> owner(UUID id) {
        return db.queryForList("""
            SELECT user_id FROM auth_sessions WHERE id=? AND expires_at > now()
            """, Long.class, id).stream().findFirst();
    }

    public void close(UUID id) {
        db.update("DELETE FROM auth_sessions WHERE id=?", id);
    }
}