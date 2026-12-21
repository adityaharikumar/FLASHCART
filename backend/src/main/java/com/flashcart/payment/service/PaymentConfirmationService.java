package com.flashcart.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import com.flashcart.payment.repository.SettlementRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentConfirmationService {
    private final SettlementRepository repository;

    // Called with a fresh payment fetched from Razorpay, never browser fields.
    @Transactional
    public String apply(JsonNode provider) {
        String ref = provider.path("id").asText("");
        String gateway = provider.path("order_id").asText("");
        if (!ref.matches("pay_[a-zA-Z0-9]+") || gateway.isBlank())
            throw new ResponseStatusException(BAD_GATEWAY);
        var ids = repository.orderIds(gateway);
        if (ids.isEmpty()) throw new ResponseStatusException(CONFLICT,"Unlinked gateway order");
        long oid = ids.get(0);
        // Lock the same order as the Day 4 expiry worker before touching inventory.
        var order = repository.lockOrder(oid);
        var payment = repository.lockPayment(oid);
        String state = provider.path("status").asText("");
        repository.recordAttempt(ref, state, oid);
        if ("CAPTURED".equals(payment.get("status"))) {
            if (ref.equals(payment.get("gateway_payment_id")) && state.equals("captured"))
                return "CAPTURED";
            if (state.equals("failed") || state.equals("authorized")) return "CAPTURED";
            return review(oid);
        }
        if ("REVIEW".equals(payment.get("status"))) return "REVIEW";
        if (!"INR".equals(provider.path("currency").asText()) ||
            provider.path("amount").asLong(-1) != (Long)order.get("total_paise") ||
            !payment.get("amount_paise").equals(order.get("total_paise"))) return review(oid);
        if (state.equals("failed") || state.equals("authorized")) {
            String next = state.toUpperCase(Locale.ROOT);
            repository.updateStatus(next, oid);
            return next;
        }
        if (!state.equals("captured") || !provider.path("captured").asBoolean()
            || provider.path("amount_refunded").asLong(0)>0
            || !"PENDING_PAYMENT".equals(order.get("status"))) return review(oid);
        var holds = repository.lockHolds(oid);
        if (holds.isEmpty() || holds.size()!=repository.lineCount(oid)) return review(oid);
        if (repository.markPaidIfCurrent(oid)!=1) return review(oid);
        for (var h : holds) {
            long variantId = (Long)h.get("variant_id");
            int qty = (Integer)h.get("quantity");
            if (repository.consumeStock(qty, variantId)!=1)
                throw new IllegalStateException("Inconsistent inventory");
        }
        repository.consumeHolds(oid);
        repository.capture(ref, oid);
        return "CAPTURED";
    }

    private String review(long oid) {
        repository.flagReview(oid);
        return "REVIEW";
    }
}