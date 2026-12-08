package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.inventory.AllocationRequest.Line;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.organization.BranchWorld;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Concurrency on real MySQL (BR-09, BR-13, FR-BR-09, ADR-008, ADR-064, ADR-065): the last unit, many parallel
 * allocations over limited stock, opposite line orders (no deadlock) and the same reference in parallel.
 */
@InventoryIntegrationTest
class AllocationConcurrencyIT extends InventoryItSupport {

    @org.springframework.beans.factory.annotation.Autowired
    com.bakeflow.inventory.application.AllocationService allocationService;

    BranchWorld world;
    long org;
    long tng;
    long cake;
    long bun;

    @BeforeEach
    void setUp() {
        world = newWorld(newApi(), "Concurrency Bakery");
        org = world.organizationId;
        tng = world.tng.getId();
        cake = stockedItem(world, "Cake").variant().getId();
        bun = stockedItem(world, "Bun").variant().getId();
    }

    @Test
    void twoRequestsForTheLastUnitExactlyOneSucceeds() throws Exception {
        for (int round = 0; round < 5; round++) {
            InventoryBatch last = stock.batch(org, tng, cake, 1, Instant.now().plus(1, ChronoUnit.DAYS));
            int round0 = round;
            List<Outcome> outcomes = race(
                    () -> allocate("last-" + round0 + "-a", new Line(cake, 1)),
                    () -> allocate("last-" + round0 + "-b", new Line(cake, 1)));
            assertThat(outcomes).containsExactlyInAnyOrder(Outcome.ALLOCATED, Outcome.SHORT);
            assertThat(stock.available(last.getId())).isZero();
        }
    }

    @Test
    void twentyParallelAllocationsNeverExceedTheStock() throws Exception {
        Instant now = Instant.now();
        InventoryBatch a = stock.batch(org, tng, cake, 10, now.plus(1, ChronoUnit.DAYS));
        InventoryBatch b = stock.batch(org, tng, cake, 15, now.plus(2, ChronoUnit.DAYS));
        List<Callable<Outcome>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            int i0 = i;
            tasks.add(() -> allocate("par-" + i0, new Line(cake, 2)));
        }
        List<Outcome> outcomes = race(tasks);
        assertThat(outcomes).filteredOn(o -> o == Outcome.ALLOCATED).hasSize(12);
        assertThat(outcomes).filteredOn(o -> o == Outcome.SHORT).hasSize(8);
        assertThat(stock.available(a.getId()) + stock.available(b.getId())).isEqualTo(1);
        Integer sold = jdbc.queryForObject(
                "SELECT SUM(qty_sold) FROM inventory_batch WHERE organization_id = ?", Integer.class, org);
        assertThat(sold).isEqualTo(24);
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM inventory_batch WHERE organization_id = ? AND (qty_available < 0"
                                + " OR qty_reserved < 0)",
                        Integer.class,
                        org))
                .isZero();
    }

    @Test
    void multiVariantRequestsInOppositeLineOrderDoNotDeadlock() throws Exception {
        Instant now = Instant.now();
        for (int i = 0; i < 3; i++) {
            stock.batch(org, tng, cake, 40, now.plus(i + 1L, ChronoUnit.DAYS));
            stock.batch(org, tng, bun, 40, now.plus(i + 1L, ChronoUnit.DAYS));
        }
        List<Callable<Outcome>> tasks = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            int i0 = i;
            tasks.add(
                    i % 2 == 0
                            ? () -> allocate("ab-" + i0, new Line(cake, 2), new Line(bun, 3))
                            : () -> allocate("ba-" + i0, new Line(bun, 3), new Line(cake, 2)));
        }
        List<Outcome> outcomes = race(tasks);
        assertThat(outcomes).as("no deadlock or lock timeout").containsOnly(Outcome.ALLOCATED);
        assertThat(inventory.sellableQuantity(org, tng, cake, AllocationPurpose.COUNTER))
                .isEqualTo(120 - 48);
        assertThat(inventory.sellableQuantity(org, tng, bun, AllocationPurpose.COUNTER))
                .isEqualTo(120 - 72);
    }

    @Test
    void theSameReferenceInParallelAllocatesOnce() throws Exception {
        InventoryBatch batch = stock.batch(org, tng, cake, 50, Instant.now().plus(1, ChronoUnit.DAYS));
        List<Callable<AllocationResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> inventory.allocate(new AllocationRequest(
                    org,
                    tng,
                    AllocationPurpose.ONLINE,
                    new StockReference("TEST", "same"),
                    List.of(new Line(cake, 4)))));
        }
        List<AllocationResult> results = new ArrayList<>();
        for (Future<AllocationResult> future : runAll(tasks)) {
            results.add(future.get());
        }
        assertThat(results)
                .extracting(AllocationResult::allocationId)
                .containsOnly(results.getFirst().allocationId());
        assertThat(results).filteredOn(r -> !r.replayed()).hasSize(1);
        assertThat(stock.reserved(batch.getId())).isEqualTo(4);
        assertThat(stock.available(batch.getId())).isEqualTo(46);
    }

    /**
     * Payment arriving exactly when the reservation expires (OQ-58, strict): the expiry job and the consume serialise
     * on the reservation row, so exactly one of them takes effect and the ledger stays consistent.
     */
    @Test
    void theReleaseJobRacingAConsumeAtExpiryLetsExactlyOneWin() throws Exception {
        InventoryBatch batch = stock.batch(org, tng, cake, 200, Instant.now().plus(1, ChronoUnit.DAYS));
        int consumed = 0;
        int released = 0;
        for (int round = 0; round < 20; round++) {
            StockReference ref = new StockReference("TEST", "race-" + round);
            AllocationResult reservation = inventory.allocate(
                    new AllocationRequest(org, tng, AllocationPurpose.ONLINE, ref, List.of(new Line(cake, 2))));
            jdbc.update(
                    "UPDATE stock_allocation SET expires_at = UTC_TIMESTAMP(6) + INTERVAL 40000 MICROSECOND"
                            + " WHERE id = ?",
                    reservation.allocationId());
            List<Callable<Boolean>> both = List.of(
                    () -> {
                        Thread.sleep(40);
                        return allocationService.releaseIfExpired(reservation.allocationId());
                    },
                    () -> {
                        Thread.sleep(40);
                        try {
                            inventory.consumeReservation(org, ref);
                            return true;
                        } catch (com.bakeflow.shared.error.BusinessRuleException e) {
                            return false;
                        }
                    });
            List<Future<Boolean>> results = runAll(both);
            boolean jobReleased = results.get(0).get();
            boolean paid = results.get(1).get();
            String status = jdbc.queryForObject(
                    "SELECT status FROM stock_allocation WHERE id = ?", String.class, reservation.allocationId());
            if (paid) {
                assertThat(jobReleased).as("round " + round).isFalse();
                assertThat(status).isEqualTo("CONSUMED");
                consumed++;
            } else {
                // the consume lost: either the job released it, or the reservation had expired before the job ran
                if (!jobReleased) {
                    assertThat(allocationService.releaseIfExpired(reservation.allocationId()))
                            .isTrue();
                }
                assertThat(jdbc.queryForObject(
                                "SELECT status FROM stock_allocation WHERE id = ?",
                                String.class,
                                reservation.allocationId()))
                        .isEqualTo("RELEASED");
                released++;
            }
            LedgerReconciliation.assertBalanced(jdbc);
        }
        assertThat(consumed + released).isEqualTo(20);
        assertThat(stock.reserved(batch.getId())).as("nothing left reserved").isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT qty_sold FROM inventory_batch WHERE id = ?", Integer.class, batch.getId()))
                .isEqualTo(2 * consumed);
    }

    enum Outcome {
        ALLOCATED,
        SHORT
    }

    private Outcome allocate(String reference, Line... lines) {
        try {
            inventory.allocate(new AllocationRequest(
                    org, tng, AllocationPurpose.COUNTER, new StockReference("TEST", reference), List.of(lines)));
            return Outcome.ALLOCATED;
        } catch (InsufficientStockException e) {
            return Outcome.SHORT;
        }
    }

    @SafeVarargs
    private List<Outcome> race(Callable<Outcome>... tasks) throws Exception {
        return race(List.of(tasks));
    }

    /** Runs the tasks at the same moment; any other exception (deadlock, lock timeout) fails the test. */
    private List<Outcome> race(List<Callable<Outcome>> tasks) throws Exception {
        List<Outcome> outcomes = new ArrayList<>();
        for (Future<Outcome> future : runAll(tasks)) {
            outcomes.add(future.get());
        }
        return outcomes;
    }

    private <T> List<Future<T>> runAll(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS))
                    .as("finished in time")
                    .isTrue();
            return futures;
        } finally {
            pool.shutdownNow();
        }
    }
}
