package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.inventory.AllocationRequest.Line;
import com.bakeflow.inventory.application.ReservationExpiryService;
import com.bakeflow.organization.BranchWorld;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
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

    @Autowired
    com.bakeflow.inventory.application.StockAdjustmentService adjustments;

    @Autowired
    com.bakeflow.inventory.application.ExpiryService expiryService;

    /** Fictitious staff IDs: only the actor key matters here (requester ≠ approver). */
    private static final long STAFF = 900_001;

    private static final long MANAGER = 900_002;

    /**
     * Runs {@code work} as a signed-in staff member of the scenario's organization (actor key and permissions), on the
     * calling thread only.
     */
    private <T> T as(long staffId, String role, java.util.function.Supplier<T> work) {
        List<org.springframework.security.core.GrantedAuthority> authorities = new ArrayList<>();
        for (String p : List.of("INVENTORY_ADJUSTMENT_RECORD", "INVENTORY_EXPIRY_WRITE_OFF", "INVENTORY_BATCH_VIEW")) {
            authorities.add(new org.springframework.security.core.authority.SimpleGrantedAuthority(p));
        }
        if ("BRANCH_MANAGER".equals(role)) {
            authorities.add(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                    "INVENTORY_ADJUSTMENT_APPROVE"));
        }
        var principal = new com.bakeflow.auth.AuthenticatedStaff(staffId, 0L, role, 0, false);
        var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                principal, null, authorities));
        org.springframework.security.core.context.SecurityContextHolder.setContext(context);
        try {
            return work.get();
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }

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
        log.info(
                "RandomisedInventoryIT seed {} movements by type: {}; adjustments by status: {}",
                seed,
                jdbc.queryForList(
                        "SELECT movement_type, COUNT(*) n FROM stock_movement WHERE organization_id = ?"
                                + " GROUP BY movement_type",
                        world.organizationId),
                jdbc.queryForList(
                        "SELECT status, COUNT(*) n FROM stock_adjustment WHERE organization_id = ?"
                                + " GROUP BY status",
                        world.organizationId));
    }

    /** One organization's random operations; thread-safe enough for the parallel phase (shared lists synced). */
    private final class Scenario {

        private final BranchWorld world;
        private final List<Long> variants;
        private final List<String> reservations = Collections.synchronizedList(new ArrayList<>());
        private final List<AllocationRequest> done = Collections.synchronizedList(new ArrayList<>());
        private final List<long[]> pendingAdjustments = Collections.synchronizedList(new ArrayList<>());
        private int operations;

        Scenario(BranchWorld world, List<Long> variants) {
            this.world = world;
            this.variants = variants;
            Instant now = Instant.now();
            for (long variant : variants) {
                jdbc.update(
                        "INSERT INTO variant_cost (organization_id, variant_id, amount, effective_from, created_at,"
                                + " created_by, updated_at, updated_by) VALUES (?, ?, 40.00, '2026-01-01 00:00:00',"
                                + " UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM')",
                        world.organizationId,
                        variant);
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
                if (kind < 8) {
                    stock.batch(
                            world.organizationId,
                            world.tng.getId(),
                            pick(random),
                            1 + random.nextInt(15),
                            Instant.now()
                                    .plus(random.nextInt(10) == 0 ? -1 : 1 + random.nextInt(72), ChronoUnit.HOURS));
                } else if (kind < 36) {
                    allocate(random, AllocationPurpose.COUNTER, id);
                } else if (kind < 56) {
                    allocate(random, AllocationPurpose.ONLINE, id);
                    reservations.add(id);
                } else if (kind < 64) {
                    take(random)
                            .ifPresent(r -> inventory.release(
                                    world.organizationId,
                                    ref(r),
                                    ReleaseReason.values()[random.nextInt(ReleaseReason.values().length)]));
                } else if (kind < 70) {
                    take(random).ifPresent(r -> inventory.consumeReservation(world.organizationId, ref(r)));
                } else if (kind < 74) {
                    take(random).ifPresent(r -> {
                        jdbc.update(
                                "UPDATE stock_allocation SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND"
                                        + " WHERE organization_id = ? AND reference_type = 'RANDOM' AND reference_id = ?"
                                        + " AND status = 'RESERVED'",
                                world.organizationId,
                                r);
                        expiry.releaseExpired();
                    });
                } else if (kind < 84) {
                    adjust(random);
                } else if (kind < 90) {
                    decide(random);
                } else if (kind < 94) {
                    writeOffExpired();
                } else if (kind < 97) {
                    toggleBlock(random);
                } else {
                    replay(random);
                }
            } catch (com.bakeflow.shared.error.ForbiddenException unexpected) {
                throw unexpected;
            } catch (com.bakeflow.shared.error.BakeFlowException expected) {
                // short stock, expired reservation or batch, stale version, reused reference, nothing to write off:
                // allowed outcomes in which nothing changed
            }
        }

        /** Staff request an adjustment of a random unexpired batch (applied or pending; variants have a cost). */
        private void adjust(Random random) {
            Long batch = randomBatch(random, "expires_at > UTC_TIMESTAMP(6)");
            if (batch == null) {
                return;
            }
            boolean increase = random.nextBoolean();
            var response = as(
                    STAFF,
                    "BRANCH_STAFF",
                    () -> adjustments.request(
                            staffCaller(STAFF, "BRANCH_STAFF"),
                            world.tng.getId(),
                            new com.bakeflow.inventory.api.dto.AdjustmentRequest(
                                    batch,
                                    increase
                                            ? com.bakeflow.inventory.domain.AdjustmentDirection.INCREASE
                                            : com.bakeflow.inventory.domain.AdjustmentDirection.DECREASE,
                                    1 + random.nextInt(9),
                                    com.bakeflow.inventory.domain.AdjustmentReason.COUNT_CORRECTION,
                                    "random count")));
            if ("PENDING".equals(response.status())) {
                pendingAdjustments.add(new long[] {response.id(), response.version()});
            }
        }

        /** A manager approves or rejects a random pending adjustment. */
        private void decide(Random random) {
            long[] pending;
            synchronized (pendingAdjustments) {
                if (pendingAdjustments.isEmpty()) {
                    return;
                }
                pending = pendingAdjustments.remove(random.nextInt(pendingAdjustments.size()));
            }
            var caller = staffCaller(MANAGER, "BRANCH_MANAGER");
            if (random.nextInt(4) > 0) {
                as(
                        MANAGER,
                        "BRANCH_MANAGER",
                        () -> adjustments.approve(
                                caller,
                                world.tng.getId(),
                                pending[0],
                                new com.bakeflow.inventory.api.dto.AdjustmentDecisionRequest(null, pending[1])));
            } else {
                as(
                        MANAGER,
                        "BRANCH_MANAGER",
                        () -> adjustments.reject(
                                caller,
                                world.tng.getId(),
                                pending[0],
                                new com.bakeflow.inventory.api.dto.AdjustmentRejectRequest("not right", pending[1])));
            }
        }

        /** Staff write off every expired batch that still has available units. */
        private void writeOffExpired() {
            List<Long> expired = jdbc.queryForList(
                    "SELECT id FROM inventory_batch WHERE organization_id = ? AND branch_id = ?"
                            + " AND expires_at <= UTC_TIMESTAMP(6) AND qty_available > 0",
                    Long.class,
                    world.organizationId,
                    world.tng.getId());
            if (!expired.isEmpty()) {
                as(
                        STAFF,
                        "BRANCH_STAFF",
                        () -> expiryService.writeOff(staffCaller(STAFF, "BRANCH_STAFF"), world.tng.getId(), expired));
            }
        }

        /** A manager blocks or unblocks a random batch with stock. */
        private void toggleBlock(Random random) {
            Long batch = randomBatch(random, "qty_available + qty_reserved > 0");
            if (batch == null) {
                return;
            }
            Map<String, Object> row =
                    jdbc.queryForMap("SELECT status, version FROM inventory_batch WHERE id = ?", batch);
            var request = new com.bakeflow.inventory.api.dto.BatchStatusRequest(
                    "random hold", ((Number) row.get("version")).longValue());
            var caller = staffCaller(MANAGER, "BRANCH_MANAGER");
            if ("BLOCKED".equals(row.get("status"))) {
                as(MANAGER, "BRANCH_MANAGER", () -> expiryService.unblock(caller, world.tng.getId(), batch, request));
            } else {
                as(MANAGER, "BRANCH_MANAGER", () -> expiryService.block(caller, world.tng.getId(), batch, request));
            }
        }

        private Long randomBatch(Random random, String condition) {
            List<Long> ids = jdbc.queryForList(
                    "SELECT id FROM inventory_batch WHERE organization_id = ? AND branch_id = ? AND " + condition,
                    Long.class,
                    world.organizationId,
                    world.tng.getId());
            return ids.isEmpty() ? null : ids.get(random.nextInt(ids.size()));
        }

        private com.bakeflow.auth.AuthenticatedStaff staffCaller(long staffId, String role) {
            return new com.bakeflow.auth.AuthenticatedStaff(staffId, world.organizationId, role, 0, false);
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
