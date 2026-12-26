package com.flashcart.refund.gateway;

import com.flashcart.refund.dto.Refund;

public interface RefundGateway {
    record Result(String id,String payment,String receipt,long amount,String currency,String status) {}
    Result submit(Refund refund);
    Result fetch(String refundId);
}
