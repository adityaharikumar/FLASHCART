package com.flashcart.day6;

import com.flashcart.refund.dto.Refund;
import com.flashcart.refund.gateway.RefundGateway;
import com.flashcart.refund.gateway.RefundGateway.Result;
import com.flashcart.refund.repository.RefundRepository;
import com.flashcart.refund.service.RefundService;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RefundServiceTest {
    private final RefundRepository repo = mock(RefundRepository.class);
    private final RefundGateway gateway = mock(RefundGateway.class);
    private final RefundService service = new RefundService(repo,gateway);
    private final UUID receipt = UUID.randomUUID();

    private Refund row(String state) {
        return new Refund(1L,"pay_A",receipt,5000L,
            state.equals("PROCESSED") ? "rfnd_A" : null,state,Instant.now());
    }

    @Test void duplicateSubmitCallsGatewayOnce() {
        var start = row("REQUESTED");
        var done = row("PROCESSED");
        when(repo.find(1L)).thenReturn(Optional.of(start)).thenReturn(Optional.of(done));
        when(repo.claim(1L)).thenReturn(true,false);
        when(gateway.submit(start)).thenReturn(
            new Result("rfnd_A","pay_A",receipt.toString(),5000L,"INR","processed"));
        when(repo.save(1L,"rfnd_A","PROCESSED")).thenReturn(1);
        assertEquals(done,service.submit(1L));
        assertEquals(done,service.submit(1L));
        verify(gateway,times(1)).submit(start);
    }

    @Test void timeoutNeedsReview() {
        when(repo.find(1L)).thenReturn(Optional.of(row("REQUESTED")));
        when(repo.claim(1L)).thenReturn(true);
        when(gateway.submit(any())).thenThrow(new IllegalStateException("timeout"));
        assertThrows(ResponseStatusException.class,() -> service.submit(1L));
        verify(repo).review(1L);
    }

    @Test void wrongAmountCannotCompleteRefund() {
        when(repo.find(1L)).thenReturn(Optional.of(row("REVIEW")));
        when(gateway.fetch("rfnd_A")).thenReturn(
            new Result("rfnd_A","pay_A",receipt.toString(),1L,"INR","processed"));
        assertThrows(ResponseStatusException.class,() -> service.reconcile(1L,"rfnd_A"));
        verify(repo,never()).save(anyLong(),anyString(),anyString());
    }
}
