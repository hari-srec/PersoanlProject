package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.catalog.TestCatalog;
import com.bakeflow.inventory.AllocationRequest.Line;
import com.bakeflow.inventory.application.StockAdjustmentService;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Stock adjustments (FR-BR-11, AS-54, ADR-066): thresholds, approval rules, confidentiality, concurrency. */
@InventoryIntegrationTest
class StockAdjustmentIT extends InventoryItSupport {

    @Autowired
    StockAdjustmentService adjustments;

    OrganizationApi api;
    BranchWorld world;
    String staff;
    String manager;
    String admin;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Adjustment Bakery");
        staff = api.accessTokenOf(world.tngStaff);
        manager = api.accessTokenOf(world.tngManager);
        admin = api.accessTokenOf(world.admin);
    }

    @Test
    void unitThresholdFiveAppliesSixWaits() throws Exception {
        InventoryBatch batch = batchWithCost("Units", "1.00", 20);
        JsonNode five = created(adjust(staff, batch, "DECREASE", 5, "COUNT_CORRECTION"));
        assertThat(five.get("status").asString()).isEqualTo("APPLIED");
        assertThat(stock.available(batch.getId())).isEqualTo(15);
        JsonNode six = created(adjust(staff, batch, "DECREASE", 6, "COUNT_CORRECTION"));
        assertThat(six.get("status").asString()).isEqualTo("PENDING");
        assertThat(six.get("requiresApproval").asBoolean()).isTrue();
        assertThat(stock.available(batch.getId())).as("pending changes nothing").isEqualTo(15);
        assertThat(movementTypes(batch)).containsExactly("RECEIPT_IN", "ADJUSTMENT_OUT");
    }

    @Test
    void valueThresholdExactly500AppliesAnd500Point01Waits() throws Exception {
        InventoryBatch at500 = batchWithCost("Five hundred", "500.00", 5);
        assertThat(created(adjust(staff, at500, "INCREASE", 1, "FOUND_STOCK"))
                        .get("status")
                        .asString())
                .isEqualTo("APPLIED");
        InventoryBatch over = batchWithCost("Over", "500.01", 5);
        JsonNode pending = created(adjust(staff, over, "INCREASE", 1, "FOUND_STOCK"));
        assertThat(pending.get("status").asString()).isEqualTo("PENDING");
        InventoryBatch twoAt250 = batchWithCost("Two", "250.01", 5);
        assertThat(created(adjust(staff, twoAt250, "DECREASE", 2, "COUNT_CORRECTION"))
                        .get("status")
                        .asString())
                .as("2 × 250.01 = 500.02")
                .isEqualTo("PENDING");
        assertThat(stock.available(at500.getId())).isEqualTo(6);
    }

    @Test
    void noStandardCostAlwaysNeedsApproval() throws Exception {
        InventoryBatch batch = batchWithCost("No cost", null, 5);
        assertThat(created(adjust(staff, batch, "INCREASE", 1, "FOUND_STOCK"))
                        .get("status")
                        .asString())
                .isEqualTo("PENDING");
    }

    @Test
    void costsAndApprovalReasonsAreShownOnlyWithTheCostPermission() throws Exception {
        InventoryBatch batch = batchWithCost("Secret", "180.50", 20);
        JsonNode asStaff = created(adjust(staff, batch, "DECREASE", 3, "COUNT_CORRECTION"));
        assertThat(asStaff.get("status").asString()).isEqualTo("PENDING");
        for (String field : List.of("approvalReason", "unitCost", "valueAtCost")) {
            assertThat(asStaff.get(field).isNull()).as(field).isTrue();
        }
        String body = api.call(HttpMethod.GET, base() + "?status=PENDING", manager, null)
                .getResponse()
                .getContentAsString();
        assertThat(body).doesNotContain("180.5", "541.5", "VALUE");
        JsonNode asAdmin = api.body(api.call(HttpMethod.GET, base() + "?status=PENDING", admin, null))
                .get("content")
                .get(0);
        assertThat(asAdmin.get("approvalReason").asString()).isEqualTo("VALUE");
        assertThat(asAdmin.get("unitCost").asString()).isEqualTo("180.50");
        assertThat(asAdmin.get("valueAtCost").asString()).isEqualTo("541.50");
        String audit = jdbc.queryForObject(
                "SELECT CAST(after_state AS CHAR) FROM audit_log WHERE entity_type = 'STOCK_ADJUSTMENT' AND entity_id = ?",
                String.class,
                String.valueOf(asStaff.get("id").asLong()));
        assertThat(audit).doesNotContain("180.5", "541.5", "unitCost", "valueAtCost");
    }

    @Test
    void approvalRulesNoSelfApprovalStaffCannotApproveCreatorCancels() throws Exception {
        InventoryBatch batch = batchWithCost("Rules", "1.00", 30);
        JsonNode own = created(adjust(manager, batch, "DECREASE", 8, "COUNT_CORRECTION"));
        expect(decide(manager, own, "approve", null), 403, "INVENTORY_SELF_APPROVAL");
        expect(decide(manager, own, "reject", "not mine"), 403, "INVENTORY_SELF_APPROVAL");
        expect(decide(staff, own, "approve", null), 403, "SHARED_FORBIDDEN");
        expect(decide(staff, own, "cancel", null), 403, "INVENTORY_NOT_CREATOR");

        JsonNode approved = ok(decide(admin, own, "approve", "counted twice"));
        assertThat(approved.get("status").asString()).isEqualTo("APPLIED");
        assertThat(approved.get("decidedBy").asString()).isEqualTo("STAFF:" + world.admin.getId());
        assertThat(stock.available(batch.getId())).isEqualTo(22);
        assertThat(jdbc.queryForObject(
                        "SELECT reference_id FROM stock_movement WHERE batch_id = ? AND movement_type = 'ADJUSTMENT_OUT'",
                        String.class,
                        batch.getId()))
                .isEqualTo(String.valueOf(own.get("id").asLong()));
        expect(decide(admin, approved, "approve", null), 409, "INVENTORY_ADJUSTMENT_NOT_PENDING");

        JsonNode toReject = created(adjust(staff, batch, "INCREASE", 9, "RECEIPT_CORRECTION"));
        expect(decide(manager, toReject, "reject", ""), 400, "SHARED_VALIDATION_FAILED");
        assertThat(ok(decide(manager, toReject, "reject", "no delivery note"))
                        .get("status")
                        .asString())
                .isEqualTo("REJECTED");
        JsonNode toCancel = created(adjust(staff, batch, "INCREASE", 9, "OTHER"));
        assertThat(ok(decide(staff, toCancel, "cancel", null)).get("status").asString())
                .isEqualTo("CANCELLED");
        assertThat(stock.available(batch.getId()))
                .as("rejected and cancelled changed nothing")
                .isEqualTo(22);

        JsonNode staffList =
                api.body(api.call(HttpMethod.GET, base(), staff, null)).get("content");
        assertThat(staffList.valueStream().map(a -> a.get("requestedBy").asString()))
                .containsOnly("STAFF:" + world.tngStaff.getId());
        assertThat(api.body(api.call(HttpMethod.GET, base(), manager, null)).get("content"))
                .hasSize(3);
    }

    @Test
    void approvingADecreaseAfterTheStockWasSoldIsRefusedAndChangesNothing() throws Exception {
        InventoryBatch batch = batchWithCost("Sold", "1.00", 10);
        JsonNode pending = created(adjust(staff, batch, "DECREASE", 8, "COUNT_CORRECTION"));
        inventory.allocate(counter("sold-first", 5));
        MvcResult refused = decide(manager, pending, "approve", null);
        expect(refused, 409, "INVENTORY_ADJUSTMENT_EXCEEDS_STOCK");
        assertThat(api.body(refused).get("detail").asString()).contains("only 5 unit(s) available");
        assertThat(stock.available(batch.getId())).isEqualTo(5);
        assertThat(status(pending)).isEqualTo("PENDING");
    }

    @Test
    void approveRacingASaleOfTheSameBatchNeverGoesNegative() throws Exception {
        for (int round = 0; round < 8; round++) {
            InventoryBatch batch = batchWithCost("Race " + round, "1.00", 10);
            JsonNode pending = created(adjust(staff, batch, "DECREASE", 7, "COUNT_CORRECTION"));
            int r = round;
            List<Callable<Boolean>> both = List.of(
                    () -> decide(manager, pending, "approve", null)
                                    .getResponse()
                                    .getStatus()
                            == 200,
                    () -> {
                        try {
                            inventory.allocate(counter("race-" + r, 6));
                            return true;
                        } catch (InsufficientStockException e) {
                            return false;
                        }
                    });
            List<Boolean> outcomes = runTogether(both);
            assertThat(outcomes).as("10 units cannot cover 7 + 6").containsExactlyInAnyOrder(true, false);
            int left = stock.available(batch.getId());
            assertThat(left).isIn(3, 4);
            LedgerReconciliation.assertBalanced(jdbc);
        }
    }

    @Test
    void expiredBatchesReasonMismatchAndBadQuantitiesAreRefused() throws Exception {
        TestCatalog.Item item = stockedItem(world, "Expired");
        cost(item, "1.00");
        InventoryBatch expired = stock.batch(
                world.organizationId,
                world.tng.getId(),
                item.variant().getId(),
                4,
                Instant.now().minus(1, ChronoUnit.HOURS));
        expect(adjust(staff, expired, "DECREASE", 1, "COUNT_CORRECTION"), 409, "INVENTORY_BATCH_EXPIRED");
        InventoryBatch fresh = batchWithCost("Fresh", "1.00", 4);
        expect(adjust(staff, fresh, "DECREASE", 1, "FOUND_STOCK"), 400, "SHARED_VALIDATION_FAILED");
        expect(adjust(staff, fresh, "INCREASE", 1, "QUALITY_HOLD"), 400, "SHARED_VALIDATION_FAILED");
        expect(adjust(staff, fresh, "INCREASE", 0, "OTHER"), 400, "SHARED_VALIDATION_FAILED");
        expect(adjust(staff, fresh, "DECREASE", 5, "COUNT_CORRECTION"), 409, "INVENTORY_ADJUSTMENT_EXCEEDS_STOCK");
        InventoryBatch annBatch = stock.batch(
                world.organizationId,
                world.ann.getId(),
                item.variant().getId(),
                4,
                Instant.now().plus(1, ChronoUnit.DAYS));
        expect(adjust(staff, annBatch, "INCREASE", 1, "OTHER"), 404, "SHARED_RESOURCE_NOT_FOUND");
    }

    @Test
    void pendingAdjustmentsExpireAfter48Hours() throws Exception {
        InventoryBatch batch = batchWithCost("Old", "1.00", 10);
        JsonNode pending = created(adjust(staff, batch, "DECREASE", 7, "COUNT_CORRECTION"));
        jdbc.update(
                "UPDATE stock_adjustment SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE id = ?",
                pending.get("id").asLong());
        expect(decide(manager, pending, "approve", null), 409, "INVENTORY_ADJUSTMENT_EXPIRED");
        assertThat(adjustments.expirePending()).isGreaterThanOrEqualTo(1);
        assertThat(status(pending)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject(
                        "SELECT decided_by FROM stock_adjustment WHERE id = ?",
                        String.class,
                        pending.get("id").asLong()))
                .isEqualTo("SYSTEM");
        expect(decide(manager, pending, "approve", null), 409, "SHARED_CONFLICT");
        JsonNode current = api.body(api.call(HttpMethod.GET, base() + "?status=EXPIRED", manager, null))
                .get("content")
                .get(0);
        expect(decide(manager, current, "approve", null), 409, "INVENTORY_ADJUSTMENT_NOT_PENDING");
        assertThat(stock.available(batch.getId())).isEqualTo(10);
    }

    // ---------------------------------------------------------------- helpers

    private InventoryBatch batchWithCost(String name, String cost, int quantity) {
        TestCatalog.Item item = stockedItem(world, name);
        if (cost != null) {
            cost(item, cost);
        }
        return stock.batch(
                world.organizationId,
                world.tng.getId(),
                item.variant().getId(),
                quantity,
                Instant.now().plus(2, ChronoUnit.DAYS));
    }

    private void cost(TestCatalog.Item item, String amount) {
        jdbc.update(
                "INSERT INTO variant_cost (organization_id, variant_id, amount, effective_from, created_at,"
                        + " created_by, updated_at, updated_by) VALUES (?, ?, ?, '2026-01-01 00:00:00', UTC_TIMESTAMP(6),"
                        + " 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM')",
                world.organizationId,
                item.variant().getId(),
                new java.math.BigDecimal(amount));
    }

    private AllocationRequest counter(String reference, int quantity) {
        long variant = jdbc.queryForObject(
                "SELECT variant_id FROM inventory_batch WHERE organization_id = ? ORDER BY id DESC LIMIT 1",
                Long.class,
                world.organizationId);
        return new AllocationRequest(
                world.organizationId,
                world.tng.getId(),
                AllocationPurpose.COUNTER,
                new StockReference("TEST", reference),
                List.of(new Line(variant, quantity)));
    }

    private String base() {
        return "/api/v1/branches/" + world.tng.getId() + "/inventory/adjustments";
    }

    private MvcResult adjust(String token, InventoryBatch batch, String direction, int quantity, String reason)
            throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("batchId", batch.getId());
        body.put("direction", direction);
        body.put("quantity", quantity);
        body.put("reason", reason);
        body.put("comment", "shelf count differs");
        return api.call(HttpMethod.POST, base(), token, body);
    }

    private MvcResult decide(String token, JsonNode adjustment, String action, String comment) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("comment", comment);
        body.put("version", adjustment.get("version").asLong());
        return api.call(HttpMethod.POST, base() + "/" + adjustment.get("id").asLong() + "/" + action, token, body);
    }

    private String status(JsonNode adjustment) {
        return jdbc.queryForObject(
                "SELECT status FROM stock_adjustment WHERE id = ?",
                String.class,
                adjustment.get("id").asLong());
    }

    private List<String> movementTypes(InventoryBatch batch) {
        return jdbc.queryForList(
                "SELECT movement_type FROM stock_movement WHERE batch_id = ? ORDER BY id", String.class, batch.getId());
    }

    private JsonNode created(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(201);
        return api.body(result);
    }

    private JsonNode ok(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(200);
        return api.body(result);
    }

    private void expect(MvcResult result, int status, String code) throws Exception {
        String content = result.getResponse().getContentAsString();
        assertThat(result.getResponse().getStatus()).as(content).isEqualTo(status);
        assertThat(api.body(result).get("code").asString()).as(content).isEqualTo(code);
    }

    private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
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
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
