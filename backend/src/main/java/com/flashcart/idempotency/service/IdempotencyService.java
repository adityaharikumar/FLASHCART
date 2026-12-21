package com.flashcart.idempotency.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import com.flashcart.idempotency.repository.IdempotencyRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class IdempotencyService {
    private final IdempotencyRepository repository;
    private final ObjectMapper mapper;

    // The unique insert waits for an in-flight transaction with the same key.
    // Only local database work belongs inside this transaction.
    @Transactional
    public JsonNode once(long uid, String op, UUID key, String input, Supplier<Object> action) {
        try {
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(input.getBytes(StandardCharsets.UTF_8)));
            int n = repository.claim(uid, op, key, hash);
            if (n == 0) {
                var row = repository.load(uid, op, key);
                if (!hash.equals(row.get("request_hash")))
                    throw new ResponseStatusException(CONFLICT,"Key reused for different request");
                return mapper.readTree((String)row.get("body"));
            }
            String json = mapper.writeValueAsString(action.get());
            repository.complete(json, uid, op, key);
            return mapper.readTree(json);
        } catch (NoSuchAlgorithmException | com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}