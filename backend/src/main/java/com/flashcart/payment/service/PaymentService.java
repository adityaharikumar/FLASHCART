package com.flashcart.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import com.flashcart.payment.repository.PaymentRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import com.flashcart.payment.dto.*;
import com.flashcart.payment.gateway.PaymentGateway;
import com.flashcart.idempotency.service.IdempotencyService;

@Service
@RequiredArgsConstructor
public class PaymentService {
    private final PaymentRepository repository;
    private final PaymentGateway gateway;
    private final PaymentConfirmationService confirmation;
    private final IdempotencyService keys;

    public PaymentResponse create(long uid,long oid,UUID key) {
        long id = keys.once(uid,"create",key,Long.toString(oid),() -> {
            var rows = repository.lockOwnedOrder(oid, uid);
            if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
            var row = rows.get(0);
            if (!"PENDING_PAYMENT".equals(row.get("status")) || !Boolean.TRUE.equals(row.get("valid")))
                throw new ResponseStatusException(CONFLICT);
            String newReceipt = "fc_"+UUID.randomUUID();
            long total = (Long)row.get("total_paise");
            repository.insertIfAbsent(oid, newReceipt, total);
            return repository.idForOrder(oid);
        }).asLong();
        var row = detail(uid,id);
        long amount = row.amountPaise();
        String receipt = row.receipt();
        if (repository.claimSend(id, oid)==1) {
            // No transaction around HTTP. A timeout leaves SENDING for manual investigation.
            var remote = gateway.create(amount,receipt);
            String rid = remote.path("id").asText("");
            if (!rid.matches("order_[a-zA-Z0-9]+") || !receipt.equals(remote.path("receipt").asText())
                || remote.path("amount").asLong(-1)!=amount || !"INR".equals(remote.path("currency").asText()))
                throw new ResponseStatusException(BAD_GATEWAY);
            repository.linkGatewayOrder(rid, id);
        }
        var current = detail(uid,id);
        if (current.gatewayOrderId()==null ||
            !Set.of("CREATED","FAILED").contains(current.status()) ||
            !current.payable())
            throw new ResponseStatusException(CONFLICT,"Check payment history before retry");
        return new PaymentResponse(id,oid,gateway.keyId(),current.gatewayOrderId(),amount,"INR");
    }

    public JsonNode verify(long uid,VerifyPaymentRequest b,UUID key) {
        long oid = b.orderId();
        var rows = repository.ownedGatewayOrders(oid, uid);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        String stored = rows.get(0);
        if (!stored.equals(b.razorpayOrderId())) throw new ResponseStatusException(CONFLICT);
        gateway.verifyCheckout(stored,b.razorpayPaymentId(),b.razorpaySignature());
        var remote = gateway.fetch(b.razorpayPaymentId());
        if (!stored.equals(remote.path("order_id").asText()) ||
            !b.razorpayPaymentId().equals(remote.path("id").asText()))
            throw new ResponseStatusException(CONFLICT);
        return keys.once(uid,"verify",key,b.orderId()+"|"+stored+"|"+b.razorpayPaymentId(),
            () -> Map.of("status",confirmation.apply(remote)));
    }

    public PaymentView detail(long uid,long id) {
        var rows = repository.findOwned(uid, id);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        return rows.get(0);
    }

    public List<PaymentView> mine(long uid) {
        return repository.history(uid);
    }

    public List<PaymentView> admin(boolean failed) {
        return repository.adminHistory(failed);
    }

    public List<String> reconcile(long id) {
        var rows = repository.findById(id);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        String rid = rows.get(0).gatewayOrderId();
        if (rid==null) throw new ResponseStatusException(CONFLICT,"Match receipt in dashboard");
        var results = new ArrayList<String>();
        for (var item : gateway.attempts(rid).path("items")) {
            if (!rid.equals(item.path("order_id").asText())) throw new ResponseStatusException(BAD_GATEWAY);
            results.add(confirmation.apply(item));
        }
        return results;
    }
}