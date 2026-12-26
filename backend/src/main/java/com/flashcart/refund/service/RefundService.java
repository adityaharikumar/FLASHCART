package com.flashcart.refund.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;
import com.flashcart.refund.repository.RefundRepository;
import com.flashcart.refund.dto.Refund;
import java.util.*;
import com.flashcart.refund.gateway.RefundGateway;
import com.flashcart.refund.gateway.RefundGateway.Result;

@Service
@RequiredArgsConstructor
public class RefundService {
    private final RefundRepository refunds;
    private final RefundGateway gateway;

    public List<Refund> open() { return refunds.open(); }

    public Refund get(long id) {
        return refunds.find(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    // The claim commits before the network call. Never resubmit after an ambiguous timeout.
    public Refund submit(long id) {
        var r = get(id);
        if (!refunds.claim(id)) return get(id);
        try {
            return accept(r,gateway.submit(r));
        } catch (RuntimeException ex) {
            refunds.review(id);
            throw new ResponseStatusException(BAD_GATEWAY,"Check refund receipt before retrying");
        }
    }

    public Refund reconcile(long id,String supplied) {
        var r = get(id);
        String ref = supplied==null ? r.gatewayRef() : supplied;
        if (ref==null || !ref.matches("rfnd_[A-Za-z0-9]+"))
            throw new ResponseStatusException(BAD_REQUEST);
        var result = gateway.fetch(ref);
        if (!ref.equals(result.id())) throw new ResponseStatusException(BAD_GATEWAY);
        return accept(r,result);
    }

    public Optional<Refund> linked(String payment) { return refunds.byPayment(payment); }

    private Refund accept(Refund r, Result result) {
        if (!result.id().matches("rfnd_[A-Za-z0-9]+") ||
            !r.paymentRef().equals(result.payment()) || !r.receipt().toString().equals(result.receipt())
            || r.amountPaise()!=result.amount() || !"INR".equals(result.currency())
            || (r.gatewayRef()!=null && !r.gatewayRef().equals(result.id())))
            throw new ResponseStatusException(CONFLICT,"Refund mismatch");
        String next = switch (result.status()) {
            case "processed" -> "PROCESSED";
            case "pending" -> "PENDING";
            case "failed" -> "FAILED";
            default -> "REVIEW";
        };
        if (refunds.save(r.orderId(),result.id(),next)==0) {
            var latest = get(r.orderId());
            if (!result.id().equals(latest.gatewayRef())) throw new ResponseStatusException(CONFLICT);
            return latest;
        }
        return get(r.orderId());
    }
}
