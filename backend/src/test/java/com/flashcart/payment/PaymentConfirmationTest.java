package com.flashcart.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flashcart.payment.repository.SettlementRepository;
import com.flashcart.payment.service.PaymentConfirmationService;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentConfirmationTest {
    private final SettlementRepository repo = mock(SettlementRepository.class);
    private final PaymentConfirmationService service = new PaymentConfirmationService(repo);
    private final com.fasterxml.jackson.databind.node.ObjectNode event = new ObjectMapper()
        .createObjectNode().put("id","pay_a").put("order_id","order_b")
        .put("status","captured").put("amount",99900).put("currency","INR").put("captured",true);

    private void arrange() {
        when(repo.orderIds("order_b")).thenReturn(List.of(1L));
        when(repo.lockOrder(1L)).thenReturn(Map.of("status","PENDING_PAYMENT","total_paise",99900L));
        when(repo.lockPayment(1L)).thenReturn(Map.of("status","CREATED","amount_paise",99900L));
        when(repo.lockHolds(1L)).thenReturn(List.of(Map.of("variant_id",5L,"quantity",2)));
        when(repo.lineCount(1L)).thenReturn(1);
    }

    @Test void capturesAndIgnoresReplay() {
        arrange();
        when(repo.markPaidIfCurrent(1L)).thenReturn(1);
        when(repo.consumeStock(2,5L)).thenReturn(1);
        assertEquals("CAPTURED",service.apply(event));
        when(repo.lockPayment(1L)).thenReturn(Map.of("status","CAPTURED","gateway_payment_id","pay_a"));
        assertEquals("CAPTURED",service.apply(event));
        verify(repo,times(1)).consumeStock(2,5L);
        verify(repo,times(1)).capture("pay_a",1L);
    }

    @Test void deadlinePassed() {
        arrange();
        when(repo.markPaidIfCurrent(1L)).thenReturn(0);
        assertEquals("REVIEW",service.apply(event));
        verify(repo,never()).consumeStock(anyInt(),anyLong());
    }

    @Test void mismatchedAmount() {
        arrange();
        assertEquals("REVIEW",service.apply(event.put("amount",1)));
        verify(repo,never()).markPaidIfCurrent(anyLong());
    }
}
