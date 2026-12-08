package com.bakeflow.inventory.infrastructure.scheduling;

import com.bakeflow.inventory.application.ExpiryService;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every 5 minutes (AS-28, NFR-07): marks batches past their expiry as EXPIRED (ADR-067). Allocation never relies on
 * it (ADR-013). ShedLock {@value #LOCK}: at most 10 minutes, at least 30 seconds (ADR-069).
 */
@Component
public class BatchExpiryJob {

    static final String LOCK = "inventory.batch-expiry";

    private final ExpiryService expiry;

    public BatchExpiryJob(ExpiryService expiry) {
        this.expiry = expiry;
    }

    @Scheduled(
            initialDelayString = "${bakeflow.inventory.batch-expiry-interval:PT5M}",
            fixedDelayString = "${bakeflow.inventory.batch-expiry-interval:PT5M}")
    @SchedulerLock(name = LOCK, lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void markExpiredBatches() {
        expiry.markExpiredBatches();
    }
}
