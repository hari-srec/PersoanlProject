package com.bakeflow.inventory.infrastructure.scheduling;

import com.bakeflow.inventory.application.ReservationExpiryService;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every minute (NFR-07): releases checkout reservations whose expiry has passed (ADR-065). Runs as actor SYSTEM. Not
 * triggered when {@code bakeflow.jobs.enabled=false} (no {@code @EnableScheduling}); tests call it directly.
 *
 * <p>ShedLock {@value #LOCK}: at most 5 minutes (a crashed instance frees the job after that), at least 10 seconds
 * (another instance does not start the same run right after).
 */
@Component
public class ReservationExpiryJob {

    private final ReservationExpiryService service;

    public ReservationExpiryJob(ReservationExpiryService service) {
        this.service = service;
    }

    static final String LOCK = "inventory.reservation-release";

    @Scheduled(
            initialDelayString = "${bakeflow.inventory.reservation-release-interval:PT1M}",
            fixedDelayString = "${bakeflow.inventory.reservation-release-interval:PT1M}")
    @SchedulerLock(name = LOCK, lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
    public void releaseExpiredReservations() {
        service.releaseExpired();
    }
}
