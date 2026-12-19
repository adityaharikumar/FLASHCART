package com.flashcart.inventory.scheduler;

import com.flashcart.inventory.service.ReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@RequiredArgsConstructor
public class ReservationExpiryJob {
    private final ReservationService reservations;

    @Scheduled(fixedDelay = 60000)
    public void run() {
        for (int i=0; i<100; i++) {
            if (!reservations.expireOne()) break;
        }
    }
}