package com.bakeflow.inventory.infrastructure.scheduling;

import com.bakeflow.inventory.application.ReservationExpiryService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every minute (NFR-07): releases checkout reservations whose expiry has passed (ADR-065). Runs as actor SYSTEM. Off
 * when {@code bakeflow.jobs.enabled=false} (tests call {@link ReservationExpiryService} directly).
 */
@Component
@ConditionalOnProperty(name = "bakeflow.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class ReservationExpiryJob {

    private final ReservationExpiryService service;

    public ReservationExpiryJob(ReservationExpiryService service) {
        this.service = service;
    }

    @Scheduled(
            initialDelayString = "${bakeflow.inventory.reservation-release-interval:PT1M}",
            fixedDelayString = "${bakeflow.inventory.reservation-release-interval:PT1M}")
    public void releaseExpiredReservations() {
        service.releaseExpired();
    }
}
