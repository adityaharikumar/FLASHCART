package com.flashcart.fulfilment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;
import com.flashcart.refund.repository.RefundRepository;
import com.flashcart.refund.dto.Refund;
import java.util.*;
import com.flashcart.fulfilment.dto.OrderFlow.*;
import com.flashcart.fulfilment.repository.FulfilmentRepository;
import com.flashcart.fulfilment.repository.FulfilmentRepository.*;

@Service
@RequiredArgsConstructor
@Transactional
public class FulfilmentService {
    private final FulfilmentRepository orders;
    private final RefundRepository refunds;

    private Order get(long id) {
        return orders.lock(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private Charge captured(Order o) {
        var c = orders.charge(o.id()).orElseThrow(() -> new ResponseStatusException(CONFLICT));
        if (!"CAPTURED".equals(c.status()) || c.reference()==null || c.amount()!=o.total())
            throw new ResponseStatusException(CONFLICT);
        return c;
    }

    public Timeline track(long uid,long id) {
        var o = get(id);
        if (o.owner()!=uid) throw new ResponseStatusException(NOT_FOUND);
        return timeline(o);
    }

    private Timeline timeline(Order o) {
        return new Timeline(o.id(),o.status(),o.stage(),o.tracking(),
            refunds.find(o.id()).map(Refund::status).orElse(null),orders.events(o.id()));
    }

    public Timeline advance(long actor,long id,Advance body) {
        var o = get(id);
        if (!"PAID".equals(o.status())) throw new ResponseStatusException(CONFLICT);
        if ((body.stage()==Stage.SHIPPED)!=(body.trackingCode()!=null))
            throw new ResponseStatusException(BAD_REQUEST);
        if (o.stage()==body.stage() && o.stage()!=Stage.UNFULFILLED &&
            (body.trackingCode()==null || body.trackingCode().equals(o.tracking()))) return timeline(o);
        boolean valid = switch (o.stage()) {
            case UNFULFILLED -> body.stage()==Stage.PACKED;
            case PACKED -> body.stage()==Stage.SHIPPED;
            case SHIPPED -> body.stage()==Stage.DELIVERED;
            case DELIVERED -> false;
        };
        if (!valid) throw new ResponseStatusException(CONFLICT);
        captured(o);
        orders.audit(actor,"");
        orders.advance(id,body.stage(),body.trackingCode());
        return timeline(get(id));
    }

    public Timeline cancel(long uid,long id,Cancel body) {
        var o = get(id);
        if (uid!=o.owner()) throw new ResponseStatusException(NOT_FOUND);
        if ("CANCELLED".equals(o.status())) return timeline(o);
        if (o.stage()!=Stage.UNFULFILLED) throw new ResponseStatusException(CONFLICT);
        boolean paid = "PAID".equals(o.status());
        if (paid) {
            var charge = captured(o);
            refunds.request(id,charge.reference(),charge.amount());
        } else if (!"PENDING_PAYMENT".equals(o.status()) || o.expired()) {
            throw new ResponseStatusException(CONFLICT);
        }
        String state = paid ? "CONSUMED" : "HELD";
        var stock = orders.lockStock(id,state);
        if (stock.isEmpty() || stock.size()!=orders.itemCount(id))
            throw new ResponseStatusException(CONFLICT);
        for (var item : stock)
            if (orders.release(item,paid ? 0 : item.quantity())!=1)
                throw new ResponseStatusException(CONFLICT);
        orders.audit(uid,body.reason().strip());
        orders.cancel(id,state);
        return timeline(get(id));
    }

    public List<Long> queue(Stage stage) { return orders.queue(stage); }
}
