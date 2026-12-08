package com.bakeflow.inventory.infrastructure.scheduling;

import com.bakeflow.inventory.application.StockAdjustmentService;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every 15 minutes: adjustments pending for 48 hours become EXPIRED (OQ-62, ADR-066). ShedLock {@value #LOCK}: at
 * most 10 minutes, at least 30 seconds (ADR-069).
 */
@Component
public class AdjustmentExpiryJob {

    static final String LOCK = "inventory.adjustment-expiry";

    private final StockAdjustmentService adjustments;

    public AdjustmentExpiryJob(StockAdjustmentService adjustments) {
        this.adjustments = adjustments;
    }

    @Scheduled(
            initialDelayString = "${bakeflow.inventory.adjustment-expiry-interval:PT15M}",
            fixedDelayString = "${bakeflow.inventory.adjustment-expiry-interval:PT15M}")
    @SchedulerLock(name = LOCK, lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void expirePendingAdjustments() {
        adjustments.expirePending();
    }
}
