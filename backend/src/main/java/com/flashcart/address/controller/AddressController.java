package com.flashcart.address.controller;

import com.flashcart.auth.dto.UserView;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.flashcart.address.dto.AddressRequest;
import com.flashcart.address.service.AddressService;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class AddressController {
    private final AddressService addresses;

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    public long create(@AuthenticationPrincipal UserView me, @Valid @RequestBody AddressRequest a) {
        return addresses.create(me.id(),a);
    }

    @GetMapping("/addresses")
    public Object list(@AuthenticationPrincipal UserView me) {
        return addresses.list(me.id());
    }

    @PutMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void edit(@AuthenticationPrincipal UserView me, @PathVariable long id, @Valid @RequestBody AddressRequest a) {
        addresses.edit(me.id(),id,a);
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal UserView me, @PathVariable long id) {
        addresses.remove(me.id(),id);
    }
}