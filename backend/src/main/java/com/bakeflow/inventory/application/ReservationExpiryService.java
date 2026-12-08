package com.bakeflow.inventory.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Releases expired checkout reservations (ADR-065, NFR-07, BR-10). Each reservation is released in its own
 * transaction through {@link AllocationService#releaseIfExpired}, so one failure never blocks the others.
 */
@Service
public class ReservationExpiryService {

    /** At most this many reservations per run; the next run continues. */
    static final int BATCH_SIZE = 200;

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryService.class);

    private final AllocationService allocations;

    public ReservationExpiryService(AllocationService allocations) {
        this.allocations = allocations;
    }

    /** Returns the number of reservations released. */
    public int releaseExpired() {
        int released = 0;
        for (long id : allocations.expiredReservationIds(BATCH_SIZE)) {
            try {
                if (allocations.releaseIfExpired(id)) {
                    released++;
                }
            } catch (RuntimeException e) {
                log.warn("Releasing expired reservation {} failed; the next run retries it", id, e);
            }
        }
        if (released > 0) {
            log.info("Released {} expired reservation(s)", released);
        }
        return released;
    }
}
