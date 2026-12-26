package com.flashcart.webhook.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import com.flashcart.webhook.repository.WebhookRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import com.flashcart.payment.gateway.PaymentGateway;
import com.flashcart.payment.service.PaymentConfirmationService;
import org.springframework.transaction.support.TransactionTemplate;


@Service
@RequiredArgsConstructor
public class WebhookService {
    private final PaymentGateway gateway;
    private final PaymentConfirmationService confirmation;
    private final ObjectMapper mapper;
    private final WebhookRepository repository;
    private final TransactionTemplate tx;
    private final com.flashcart.refund.service.RefundService refunds;

    public void receive(byte[] raw, String signature, String eventId) throws java.io.IOException {
        gateway.verifyHook(raw,signature);
        if (eventId.isBlank() || eventId.length()>150) throw new ResponseStatusException(BAD_REQUEST);
        if (Boolean.TRUE.equals(repository.processed(eventId))) return;
        var body = mapper.readTree(raw);
        String event = body.path("event").asText();
        if (!Set.of("payment.authorized","payment.captured","payment.failed","order.paid",
                "refund.processed").contains(event)) return;
        var payload = body.path("payload");
        String ref = event.equals("refund.processed")
            ? payload.path("refund").path("entity").path("payment_id").asText()
            : payload.path("payment").path("entity").path("id").asText();
        if (!ref.matches("pay_[a-zA-Z0-9]+")) throw new ResponseStatusException(BAD_REQUEST);
        if (event.equals("refund.processed")) {
            var linked = refunds.linked(ref);
            if (linked.isPresent()) {
                String refundId = payload.path("refund").path("entity").path("id").asText("");
                var checked = refunds.reconcile(linked.get().orderId(),refundId);
                if (!"PROCESSED".equals(checked.status()))
                    throw new ResponseStatusException(CONFLICT,"Refund not confirmed yet");
                tx.executeWithoutResult(transaction -> {
                    if (repository.claim(eventId,event,ref)==1)
                        repository.complete(eventId,checked.status());
                });
                return;
            }
        }
        var payment = gateway.fetch(ref);
        if (!ref.equals(payment.path("id").asText())) throw new ResponseStatusException(BAD_GATEWAY);
        tx.executeWithoutResult(transaction -> {
            if (repository.claim(eventId, event, ref)==0) return;
            String result = confirmation.apply(payment);
            repository.complete(result, eventId);
        });
    }
}
