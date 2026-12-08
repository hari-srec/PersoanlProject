package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.inventory.AllocationRequest.Line;
import com.bakeflow.inventory.infrastructure.scheduling.ReservationExpiryJob;
import com.bakeflow.organization.BranchWorld;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** ShedLock (ADR-025): a job does nothing while another instance holds its lock, and runs once the lock is free. */
@InventoryIntegrationTest
class SchedulerLockIT extends InventoryItSupport {

    private static final String LOCK = "inventory.reservation-release";

    @Autowired
    ReservationExpiryJob job;

    /** Expires the lock rather than deleting the row (ShedLock only updates rows it has created once). */
    @AfterEach
    void freeLock() {
        jdbc.update("UPDATE shedlock SET lock_until = UTC_TIMESTAMP(3) - INTERVAL 1 SECOND WHERE name = ?", LOCK);
    }

    @Autowired
    org.springframework.context.ApplicationContext context;

    /** bakeflow.jobs.enabled=false really switches scheduling off: no scheduled-annotation processor exists. */
    @Test
    void noScheduledJobsRunInTests() {
        assertThat(context.getBeansOfType(
                        org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor.class))
                .isEmpty();
    }

    @Test
    void theReservationJobSkipsWhileAnotherInstanceHoldsTheLock() {
        BranchWorld world = newWorld(newApi(), "Lock Bakery");
        long cake = stockedItem(world, "Cake").variant().getId();
        stock.batch(
                world.organizationId, world.tng.getId(), cake, 5, Instant.now().plus(1, ChronoUnit.DAYS));
        inventory.allocate(new AllocationRequest(
                world.organizationId,
                world.tng.getId(),
                AllocationPurpose.ONLINE,
                new StockReference("TEST", "locked"),
                List.of(new Line(cake, 2))));
        jdbc.update(
                "UPDATE stock_allocation SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND"
                        + " WHERE organization_id = ? AND reference_id = 'locked'",
                world.organizationId);

        jdbc.update(
                "INSERT INTO shedlock (name, lock_until, locked_at, locked_by)"
                        + " VALUES (?, UTC_TIMESTAMP(3) + INTERVAL 5 MINUTE, UTC_TIMESTAMP(3), 'other-instance')"
                        + " ON DUPLICATE KEY UPDATE lock_until = VALUES(lock_until), locked_at = VALUES(locked_at),"
                        + " locked_by = VALUES(locked_by)",
                LOCK);
        job.releaseExpiredReservations();
        assertThat(status(world.organizationId))
                .as("another instance holds the lock")
                .isEqualTo("RESERVED");

        jdbc.update("UPDATE shedlock SET lock_until = UTC_TIMESTAMP(3) - INTERVAL 1 SECOND WHERE name = ?", LOCK);
        job.releaseExpiredReservations();
        assertThat(status(world.organizationId)).isEqualTo("RELEASED");
        assertThat(jdbc.queryForObject("SELECT locked_by FROM shedlock WHERE name = ?", String.class, LOCK))
                .as("this instance took the lock")
                .isNotEqualTo("other-instance");
    }

    private String status(long org) {
        return jdbc.queryForObject(
                "SELECT status FROM stock_allocation WHERE organization_id = ? AND reference_id = 'locked'",
                String.class,
                org);
    }
}
