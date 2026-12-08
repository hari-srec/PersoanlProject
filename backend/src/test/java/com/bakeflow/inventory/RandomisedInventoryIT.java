package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.inventory.AllocationRequest.Line;
import com.bakeflow.inventory.application.ReservationExpiryService;
import com.bakeflow.organization.BranchWorld;
import com.bakeflow.shared.error.BusinessRuleException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Many random mixed operations (receipts, counter sales, reservations, releases, consumption, expiry, replays),
 * first sequentially and then from several threads; the ledger must reconcile throughout (owner requirement,
 * ADR-063) and no quantity may go negative (BR-13). The seed is logged so a failure can be replayed.
 */
@InventoryIntegrationTest
class RandomisedInventoryIT extends InventoryItSupport {

    private static final Logger log = LoggerFactory.getLogger(RandomisedInventoryIT.class);

    @Autowired
    ReservationExpiryService expiry;

    /**
     * {@code -Dbakeflow.random.seed=<n>} replays one seed; {@code -Dbakeflow.random.runs=<n>} runs n scenarios with
     * seeds seed, seed + 1, … (default 1 run with a time-based seed). Every seed and its result is logged.
     */
    @Test
    void mixedOperationsKeepTheLedgerReconciled() throws Exception {
        long baseSeed = Long.getLong("bakeflow.random.seed", System.nanoTime());
        int runs = Integer.getInteger("bakeflow.random.runs", 1);
        for (int run = 0; run < runs; run++) {
            long seed = baseSeed + run;
            log.info(
                    "RandomisedInventoryIT run {}/{} seed = {} (rerun with -Dbakeflow.random.seed={})",
                    run + 1,
                    runs,
                    seed,
                    seed);
            runScenario(seed);
            log.info("RandomisedInventoryIT seed {} passed", seed);
        }
    }

    private void runScenario(long seed) throws Exception {
        BranchWorld world = newWorld(newApi(), "Random Bakery " + seed);
        Scenario scenario = new Scenario(
                world,
                List.of(
                        stockedItem(world, "A").variant().getId(),
                        stockedItem(world, "B").variant().getId(),
                        stockedItem(world, "C").variant().getId()));
        Random random = new Random(seed);
        for (int i = 0; i < 300; i++) {
            scenario.step(random, "s" + i);
            if (i % 50 == 49) {
                LedgerReconciliation.assertBalanced(jdbc);
                scenario.assertNothingNegative();
            }
        }

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Void>> workers = new ArrayList<>();
            for (int t = 0; t < 4; t++) {
                long workerSeed = seed * 31 + t + 1;
                int worker = t;
                workers.add(() -> {
                    Random r = new Random(workerSeed);
                    for (int i = 0; i < 60; i++) {
                        scenario.step(r, "p" + worker + "-" + i);
                    }
                    return null;
                });
            }
            for (Future<Void> future : pool.invokeAll(workers)) {
                future.get();
            }
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        } finally {
            pool.shutdownNow();
        }
        LedgerReconciliation.assertBalanced(jdbc);
        scenario.assertNothingNegative();
        assertThat(scenario.operations()).as("operations really ran").isGreaterThan(300);
    }

    /** One organization's random operations; thread-safe enough for the parallel phase (shared lists synced). */
    private final class Scenario {

        private final BranchWorld world;
        private final List<Long> variants;
        private final List<String> reservations = Collections.synchronizedList(new ArrayList<>());
        private final List<AllocationRequest> done = Collections.synchronizedList(new ArrayList<>());
        private int operations;

        Scenario(BranchWorld world, List<Long> variants) {
            this.world = world;
            this.variants = variants;
            Instant now = Instant.now();
            for (long variant : variants) {
                stock.batch(world.organizationId, world.tng.getId(), variant, 20, now.plus(2, ChronoUnit.DAYS));
                stock.batch(world.organizationId, world.tng.getId(), variant, 10, now.plus(1, ChronoUnit.HOURS));
                stock.batch(world.organizationId, world.tng.getId(), variant, 10, now.minus(1, ChronoUnit.HOURS));
            }
        }

        synchronized int operations() {
            return operations;
        }

        void step(Random random, String id) {
            synchronized (this) {
                operations++;
            }
            int kind = random.nextInt(100);
            try {
                if (kind < 10) {
                    stock.batch(
                            world.organizationId,
                            world.tng.getId(),
                            pick(random),
                            1 + random.nextInt(15),
                            Instant.now().plus(1 + random.nextInt(72), ChronoUnit.HOURS));
                } else if (kind < 45) {
                    allocate(random, AllocationPurpose.COUNTER, id);
                } else if (kind < 70) {
                    allocate(random, AllocationPurpose.ONLINE, id);
                    reservations.add(id);
                } else if (kind < 80) {
                    take(random)
                            .ifPresent(r -> inventory.release(
                                    world.organizationId,
                                    ref(r),
                                    ReleaseReason.values()[random.nextInt(ReleaseReason.values().length)]));
                } else if (kind < 88) {
                    take(random).ifPresent(r -> inventory.consumeReservation(world.organizationId, ref(r)));
                } else if (kind < 94) {
                    take(random).ifPresent(r -> {
                        jdbc.update(
                                "UPDATE stock_allocation SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND"
                                        + " WHERE organization_id = ? AND reference_type = 'RANDOM' AND reference_id = ?"
                                        + " AND status = 'RESERVED'",
                                world.organizationId,
                                r);
                        expiry.releaseExpired();
                    });
                } else {
                    replay(random);
                }
            } catch (BusinessRuleException expected) {
                // short stock, an expired reservation or a reused reference: allowed outcomes, nothing changed
            }
        }

        private void allocate(Random random, AllocationPurpose purpose, String id) {
            List<Line> lines = new ArrayList<>();
            int count = 1 + random.nextInt(3);
            for (int i = 0; i < count; i++) {
                lines.add(new Line(pick(random), 1 + random.nextInt(6)));
            }
            AllocationRequest request =
                    new AllocationRequest(world.organizationId, world.tng.getId(), purpose, ref(id), lines);
            inventory.allocate(request);
            done.add(request);
        }

        private void replay(Random random) {
            AllocationRequest previous;
            synchronized (done) {
                if (done.isEmpty()) {
                    return;
                }
                previous = done.get(random.nextInt(done.size()));
            }
            assertThat(inventory.allocate(previous).replayed()).isTrue();
        }

        private java.util.Optional<String> take(Random random) {
            synchronized (reservations) {
                if (reservations.isEmpty()) {
                    return java.util.Optional.empty();
                }
                return java.util.Optional.of(reservations.remove(random.nextInt(reservations.size())));
            }
        }

        private long pick(Random random) {
            return variants.get(random.nextInt(variants.size()));
        }

        void assertNothingNegative() {
            assertThat(jdbc.queryForObject(
                            "SELECT COUNT(*) FROM inventory_batch WHERE organization_id = ? AND (qty_available < 0"
                                    + " OR qty_reserved < 0 OR qty_sold < 0)",
                            Integer.class,
                            world.organizationId))
                    .isZero();
            assertThat(jdbc.queryForObject(
                            "SELECT COUNT(*) FROM stock_movement m JOIN inventory_batch b ON b.id = m.batch_id"
                                    + " WHERE b.organization_id = ? AND REGEXP_LIKE(m.movement_type,"
                                    + " '^(SALE_OUT|RESERVE)$', 'c') AND m.created_at >= b.expires_at",
                            Integer.class,
                            world.organizationId))
                    .as("nothing allocated from a batch at or after its expiry (BR-05)")
                    .isZero();
        }

        private StockReference ref(String id) {
            return new StockReference("RANDOM", id);
        }
    }
}
