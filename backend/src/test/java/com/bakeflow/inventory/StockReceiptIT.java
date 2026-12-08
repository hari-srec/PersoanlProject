package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.catalog.TestCatalog;
import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.shared.time.BusinessTime;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Stock receipt (FR-BR-05, inventory-api.md §3, OQ-57): batch numbers, dates, ledger, audit, branch rules. */
@InventoryIntegrationTest
class StockReceiptIT extends InventoryItSupport {

    OrganizationApi api;
    BranchWorld world;
    TestCatalog.Item item;
    String staff;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Receipt Bakery");
        item = stockedItem(world, "Receipt");
        staff = api.accessTokenOf(world.tngStaff);
    }

    @Test
    void staffReceiveStockIntoANumberedBatchWithLedgerRowAndAudit() throws Exception {
        Instant mfg = Instant.now().minus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        JsonNode first = created(receipt(staff, body(item.variant().getId(), 24, mfg, null, "LOT-7781")));
        String prefix = "TNG-" + DateTimeFormatter.ofPattern("yyMMdd").format(BusinessTime.businessDate(Instant.now()));
        assertThat(first.get("batchNumber").asString()).isEqualTo(prefix + "-0001");
        assertThat(first.get("expiresAt").asString())
                .as("default expiry = manufactured + 24 h shelf life")
                .isEqualTo(mfg.plus(24, ChronoUnit.HOURS).toString());
        assertThat(first.get("quantities").get("received").asInt()).isEqualTo(24);
        assertThat(first.get("quantities").get("available").asInt()).isEqualTo(24);
        assertThat(first.get("source").asString()).isEqualTo("RECEIPT");
        assertThat(first.get("supplierLot").asString()).isEqualTo("LOT-7781");
        assertThat(first.get("status").asString()).isEqualTo("ACTIVE");
        assertThat(first.get("expired").asBoolean()).isFalse();
        assertThat(first.get("sku").asString()).isEqualTo(item.variant().getSku());

        long batchId = first.get("id").asLong();
        Map<String, Object> movement = jdbc.queryForMap("SELECT * FROM stock_movement WHERE batch_id = ?", batchId);
        assertThat(movement.get("movement_type")).isEqualTo("RECEIPT_IN");
        assertThat(movement.get("quantity")).isEqualTo(24);
        assertThat(movement.get("reference_type")).isEqualTo("STOCK_RECEIPT");
        assertThat(movement.get("reference_id")).isEqualTo(prefix + "-0001");
        assertThat(movement.get("created_by")).isEqualTo("STAFF:" + world.tngStaff.getId());
        assertThat(movement.get("actor_role")).isEqualTo("BRANCH_STAFF");
        assertThat(movement.get("correlation_id")).isNotNull();

        List<Map<String, Object>> audit = api.auditRows("INVENTORY_BATCH", batchId);
        assertThat(audit).hasSize(1);
        assertThat(audit.getFirst().get("action")).isEqualTo("STOCK_RECEIVED");
        assertThat(jdbc.queryForObject(
                        "SELECT branch_id FROM audit_log WHERE entity_type = 'INVENTORY_BATCH' AND entity_id = ?",
                        Long.class,
                        String.valueOf(batchId)))
                .isEqualTo(world.tng.getId());
        assertThat(api.jsonOf(audit.getFirst().get("after_state"))
                        .get("quantity")
                        .asInt())
                .isEqualTo(24);

        JsonNode second = created(receipt(
                api.accessTokenOf(world.tngManager),
                body(item.variant().getId(), 5, mfg, mfg.plus(3, ChronoUnit.DAYS), null)));
        assertThat(second.get("batchNumber").asString()).isEqualTo(prefix + "-0002");
        assertThat(second.get("expiresAt").asString())
                .isEqualTo(mfg.plus(3, ChronoUnit.DAYS).toString());
        JsonNode atAnnaNagar = created(api.call(
                HttpMethod.POST,
                receiptsOf(world.ann.getId()),
                api.accessTokenOf(world.admin),
                body(item.variant().getId(), 1, mfg, null, null)));
        assertThat(atAnnaNagar.get("batchNumber").asString())
                .as("numbers are per branch")
                .startsWith("ANN-")
                .endsWith("-0001");
    }

    @Test
    void onlyVariantsSwitchedOnAtTheBranchCanBeReceived() throws Exception {
        Instant mfg = Instant.now().minus(1, ChronoUnit.HOURS);
        TestCatalog.Item notStocked = catalog.item(world.organizationId, "Not stocked", true);
        expectProblem(
                receipt(staff, body(notStocked.variant().getId(), 1, mfg, null, null)),
                409,
                "INVENTORY_VARIANT_NOT_STOCKED");
        jdbc.update(
                "UPDATE product_variant SET is_active = FALSE WHERE id = ?",
                item.variant().getId());
        expectProblem(
                receipt(staff, body(item.variant().getId(), 1, mfg, null, null)), 409, "INVENTORY_VARIANT_NOT_STOCKED");
        expectProblem(receipt(staff, body(999_999_999L, 1, mfg, null, null)), 404, "SHARED_RESOURCE_NOT_FOUND");
        TestCatalog.Item theirs = catalog.item(newWorld(api, "Other Receipt Bakery").organizationId, "Theirs", true);
        expectProblem(
                receipt(staff, body(theirs.variant().getId(), 1, mfg, null, null)), 404, "SHARED_RESOURCE_NOT_FOUND");
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM inventory_batch WHERE organization_id = ?",
                        Integer.class,
                        world.organizationId))
                .isZero();
    }

    @Test
    void manufacturedAndExpiryTimesFollowTheOwnerRules() throws Exception {
        long variant = item.variant().getId();
        Instant now = Instant.now();
        expectProblem(
                receipt(staff, body(variant, 1, now.plus(10, ChronoUnit.MINUTES), null, null)),
                422,
                "INVENTORY_MANUFACTURED_AT_OUT_OF_RANGE");
        expectProblem(
                receipt(staff, body(variant, 1, now.minus(181, ChronoUnit.DAYS), now.plus(1, ChronoUnit.DAYS), null)),
                422,
                "INVENTORY_MANUFACTURED_AT_OUT_OF_RANGE");
        expectProblem(
                receipt(staff, body(variant, 1, now.minus(2, ChronoUnit.DAYS), null, null)),
                422,
                "INVENTORY_EXPIRY_INVALID");
        expectProblem(
                receipt(staff, body(variant, 1, now.minus(1, ChronoUnit.HOURS), now.minus(2, ChronoUnit.HOURS), null)),
                422,
                "INVENTORY_EXPIRY_INVALID");
        expectProblem(
                receipt(staff, body(variant, 1, now.minus(1, ChronoUnit.HOURS), now.plus(800, ChronoUnit.DAYS), null)),
                422,
                "INVENTORY_EXPIRY_INVALID");

        assertThat(receipt(staff, body(variant, 1, now.plus(2, ChronoUnit.MINUTES), null, null))
                        .getResponse()
                        .getStatus())
                .as("up to 5 minutes of clock skew")
                .isEqualTo(201);
        assertThat(receipt(
                                staff,
                                body(
                                        variant,
                                        1,
                                        now.minus(179, ChronoUnit.DAYS),
                                        now.plus(30, ChronoUnit.DAYS),
                                        "PACKED"))
                        .getResponse()
                        .getStatus())
                .as("bought-in goods up to 180 days old")
                .isEqualTo(201);
    }

    @Test
    void invalidBodiesAreRejectedWithFieldErrors() throws Exception {
        Instant mfg = Instant.now().minus(1, ChronoUnit.HOURS);
        long variant = item.variant().getId();
        expectProblem(receipt(staff, body(variant, 0, mfg, null, null)), 400, "SHARED_VALIDATION_FAILED");
        expectProblem(receipt(staff, body(variant, 100_001, mfg, null, null)), 400, "SHARED_VALIDATION_FAILED");
        expectProblem(receipt(staff, body(variant, 1, mfg, null, "<lot>")), 400, "SHARED_VALIDATION_FAILED");
        Map<String, Object> noDate = body(variant, 1, mfg, null, null);
        noDate.remove("manufacturedAt");
        expectProblem(receipt(staff, noDate), 400, "SHARED_VALIDATION_FAILED");
    }

    @Test
    void inactiveBranchesCannotReceiveStock() throws Exception {
        jdbc.update("UPDATE branch SET is_active = FALSE WHERE id = ?", world.tng.getId());
        expectProblem(
                receipt(api.accessTokenOf(world.admin), body(item.variant().getId(), 1, Instant.now(), null, null)),
                409,
                "ORGANIZATION_BRANCH_INACTIVE");
    }

    @Test
    void concurrentReceiptsGetDistinctBatchNumbers() throws Exception {
        String manager = api.accessTokenOf(world.tngManager);
        Instant mfg = Instant.now().minus(1, ChronoUnit.HOURS);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> receipt(manager, body(item.variant().getId(), 1, mfg, null, null))
                    .getResponse()
                    .getStatus());
        }
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            for (Future<Integer> status : pool.invokeAll(tasks)) {
                assertThat(status.get()).isEqualTo(201);
            }
        } finally {
            pool.shutdownNow();
        }
        List<String> numbers = jdbc.queryForList(
                "SELECT batch_number FROM inventory_batch WHERE branch_id = ? ORDER BY batch_number",
                String.class,
                world.tng.getId());
        assertThat(numbers).hasSize(8).doesNotHaveDuplicates();
        assertThat(numbers.getLast()).endsWith("-0008");
    }

    private MvcResult receipt(String token, Map<String, Object> body) throws Exception {
        return api.call(HttpMethod.POST, receiptsOf(world.tng.getId()), token, body);
    }

    private static String receiptsOf(long branchId) {
        return "/api/v1/branches/" + branchId + "/inventory/receipts";
    }

    private static Map<String, Object> body(
            long variantId, int quantity, Instant manufacturedAt, Instant expiresAt, String supplierLot) {
        Map<String, Object> body = new HashMap<>();
        body.put("variantId", variantId);
        body.put("quantity", quantity);
        body.put("manufacturedAt", manufacturedAt.toString());
        body.put("expiresAt", expiresAt == null ? null : expiresAt.toString());
        body.put("supplierLot", supplierLot);
        return body;
    }

    private JsonNode created(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(201);
        return api.body(result);
    }

    private void expectProblem(MvcResult result, int status, String code) throws Exception {
        String content = result.getResponse().getContentAsString();
        assertThat(result.getResponse().getStatus()).as(content).isEqualTo(status);
        assertThat(api.body(result).get("code").asString()).as(content).isEqualTo(code);
    }
}
