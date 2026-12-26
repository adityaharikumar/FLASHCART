package com.flashcart.refund.gateway;

import com.flashcart.refund.dto.Refund;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import java.util.Map;

@Component
public class RazorpayRefundGateway implements RefundGateway {
    private final RestClient client;

    public RazorpayRefundGateway(@Value("${RAZORPAY_KEY_ID}") String id,
                                 @Value("${RAZORPAY_KEY_SECRET}") String secret) {
        if (!id.startsWith("rzp_test_") || secret.isBlank())
            throw new IllegalArgumentException("Test credentials required");
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        client = RestClient.builder().baseUrl("https://api.razorpay.com/v1")
            .requestFactory(factory).defaultHeaders(h -> h.setBasicAuth(id,secret)).build();
    }

    public Result submit(Refund r) {
        var data = client.post().uri("/payments/{id}/refund",r.paymentRef())
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("amount",r.amountPaise(),"speed","normal","receipt",r.receipt().toString()))
            .retrieve().body(JsonNode.class);
        return map(data);
    }

    public Result fetch(String id) {
        return map(client.get().uri("/refunds/{id}",id).retrieve().body(JsonNode.class));
    }

    private Result map(JsonNode n) {
        if (n==null) throw new IllegalStateException("Empty provider reply");
        return new Result(n.path("id").asText(""),n.path("payment_id").asText(""),
            n.path("receipt").asText(""),n.path("amount").asLong(-1),
            n.path("currency").asText(""),n.path("status").asText(""));
    }
}
