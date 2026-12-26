package com.flashcart.fulfilment.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import com.flashcart.auth.dto.UserView;
import com.flashcart.fulfilment.dto.OrderFlow.*;
import com.flashcart.fulfilment.service.FulfilmentService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class FulfilmentController {
    private final FulfilmentService service;

    @GetMapping("/orders/{id}/timeline")
    public Timeline timeline(@AuthenticationPrincipal UserView me,@PathVariable long id) {
        return service.track(me.id(),id);
    }

    @PostMapping("/orders/{id}/cancel")
    public Timeline cancel(@AuthenticationPrincipal UserView me,@PathVariable long id,
                           @Valid @RequestBody Cancel body) {
        return service.cancel(me.id(),id,body);
    }

    @GetMapping("/admin/fulfilment")
    public List<Long> queue(@RequestParam(defaultValue="UNFULFILLED") Stage stage) {
        return service.queue(stage);
    }

    @PatchMapping("/admin/orders/{id}/fulfilment")
    public Timeline advance(@AuthenticationPrincipal UserView me,@PathVariable long id,
                            @Valid @RequestBody Advance body) {
        return service.advance(me.id(),id,body);
    }
}
