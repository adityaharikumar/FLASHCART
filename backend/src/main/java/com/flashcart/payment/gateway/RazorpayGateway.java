package com.flashcart.payment.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@Component
public class RazorpayGateway implements PaymentGateway {
    private final RestClient client;
    private final String secret;
    private final String hook;
    private final String keyId;

    public String keyId() { return keyId; }

    public RazorpayGateway(@Value("${RAZORPAY_KEY_ID}") String key,
                           @Value("${RAZORPAY_KEY_SECRET}") String secret,
                           @Value("${RAZORPAY_WEBHOOK_SECRET}") String hook) {
        if (!key.startsWith("rzp_test_") || secret.isBlank() || hook.isBlank() || hook.equals(secret))
            throw new IllegalArgumentException("Use test keys and a distinct webhook secret");
        keyId = key;
        this.secret = secret;
        this.hook = hook;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        client = RestClient.builder().baseUrl("https://api.razorpay.com/v1")
            .requestFactory(factory).defaultHeaders(h -> h.setBasicAuth(key,secret)).build();
    }

    public JsonNode create(long amount, String receipt) {
        return client.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("amount",amount,"currency","INR","receipt",receipt))
            .retrieve().body(JsonNode.class);
    }

    public JsonNode fetch(String payment) {
        return client.get().uri("/payments/{id}",payment).retrieve().body(JsonNode.class);
    }

    public JsonNode attempts(String order) {
        return client.get().uri("/orders/{id}/payments",order).retrieve().body(JsonNode.class);
    }

    public void verifyCheckout(String storedOrder,String payment,String signature) {
        verify((storedOrder+"|"+payment).getBytes(UTF_8),signature,secret);
    }

    public void verifyHook(byte[] raw,String signature) {
        verify(raw,signature,hook);
    }

    private void verify(byte[] data,String signature,String key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(UTF_8),"HmacSHA256"));
            if (!signature.matches("[a-fA-F0-9]{64}") ||
                !MessageDigest.isEqual(mac.doFinal(data),HexFormat.of().parseHex(signature)))
                throw new ResponseStatusException(UNAUTHORIZED,"Invalid signature");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}