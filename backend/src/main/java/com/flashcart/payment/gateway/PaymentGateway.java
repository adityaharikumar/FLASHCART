package com.flashcart.payment.gateway;

import com.fasterxml.jackson.databind.JsonNode;

public interface PaymentGateway {
    String keyId();
    JsonNode create(long amount, String receipt);
    JsonNode fetch(String payment);
    JsonNode attempts(String order);
    void verifyCheckout(String storedOrder, String payment, String signature);
    void verifyHook(byte[] raw, String signature);
}