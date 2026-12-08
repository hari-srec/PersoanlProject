package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.catalog.TestCatalog;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.domain.MovementKind;
import com.bakeflow.inventory.domain.StockMovement;
import com.bakeflow.inventory.infrastructure.persistence.InventoryBatchRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockMovementRepository;
import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.shared.security.CurrentActor;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** Stock views and movement history (FR-BR-06, FR-BR-07, inventory-api.md §4–5); expiry derived (ADR-013). */
@InventoryIntegrationTest
class StockViewIT extends InventoryItSupport {

    @Autowired
    InventoryBatchRepository batches;

    @Autowired
    StockMovementRepository movements;

    @Autowired
    TransactionTemplate tx;

    OrganizationApi api;
    BranchWorld world;
    TestCatalog.Item cake;
    TestCatalog.Item bun;
    String staff;
    InventoryBatch fresh;
    InventoryBatch soon;
    InventoryBatch expired;
    InventoryBatch emptied;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "View Bakery");
        cake = stockedItem(world, "Cake");
        bun = stockedItem(world, "Bun");
        staff = api.accessTokenOf(world.tngStaff);
        Instant now = Instant.now();
        long tng = world.tng.getId();
        long cakeId = cake.variant().getId();
        fresh = stock.batch(world.organizationId, tng, cakeId, 10, now.plus(2, ChronoUnit.DAYS));
        soon = stock.batch(world.organizationId, tng, cakeId, 4, now.plus(1, ChronoUnit.HOURS));
        expired = stock.batch(world.organizationId, tng, cakeId, 3, now.minus(1, ChronoUnit.HOURS));
        emptied = stock.batch(world.organizationId, tng, cakeId, 2, now.plus(5, ChronoUnit.DAYS));
        apply(emptied, MovementKind.SALE_OUT, 2);
        apply(fresh, MovementKind.RESERVE, 1);
        stock.batch(world.organizationId, tng, bun.variant().getId(), 6, now.plus(3, ChronoUnit.HOURS));
        stock.batch(world.organizationId, world.ann.getId(), cakeId, 50, now.plus(2, ChronoUnit.DAYS));
    }

    @Test
    void stockSummarySeparatesSellableOnlineReservedAndExpiredUnits() throws Exception {
        JsonNode rows = ok(get("/stock"));
        assertThat(rows).hasSize(2);
        JsonNode cakeRow = row(rows, cake.variant().getId());
        assertThat(cakeRow.get("sellableQuantity").asInt())
                .as("fresh 9 + soon 4")
                .isEqualTo(13);
        assertThat(cakeRow.get("onlineSellableQuantity").asInt())
                .as("the batch expiring within the 2 h online cut-off is not offered online")
                .isEqualTo(9);
        assertThat(cakeRow.get("reservedQuantity").asInt()).isEqualTo(1);
        assertThat(cakeRow.get("expiredQuantity").asInt()).isEqualTo(3);
        assertThat(cakeRow.get("activeBatchCount").asInt()).isEqualTo(2);
        assertThat(Instant.parse(cakeRow.get("nextExpiresAt").asString())).isEqualTo(soon.getExpiresAt());
        assertThat(row(rows, bun.variant().getId()).get("sellableQuantity").asInt())
                .isEqualTo(6);
        assertThat(ok(get(world.ann.getId(), "/stock", api.accessTokenOf(world.annStaff))))
                .as("Anna Nagar's stock is separate (BR-01)")
                .hasSize(1);
    }

    @Test
    void batchesAreListedInFefoOrderWithDerivedExpiry() throws Exception {
        JsonNode open = ok(get("/variants/" + cake.variant().getId() + "/batches"));
        assertThat(open.valueStream().map(b -> b.get("id").asLong()))
                .containsExactly(expired.getId(), soon.getId(), fresh.getId());
        assertThat(open.get(0).get("expired").asBoolean()).isTrue();
        assertThat(open.get(0).get("status").asString())
                .as("stored status not yet updated by the 3.6 job")
                .isEqualTo("ACTIVE");
        assertThat(open.get(1).get("sellableOnline").asBoolean()).isFalse();
        assertThat(open.get(2).get("sellableOnline").asBoolean()).isTrue();
        assertThat(open.get(2).get("quantities").get("reserved").asInt()).isEqualTo(1);
        JsonNode all = ok(get("/variants/" + cake.variant().getId() + "/batches?includeClosed=true"));
        assertThat(all.valueStream().map(b -> b.get("id").asLong()))
                .containsExactly(expired.getId(), soon.getId(), fresh.getId(), emptied.getId());
        assertThat(all.get(3).get("status").asString()).isEqualTo("DEPLETED");
        assertThat(get("/variants/999999999/batches").getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void expiringListIncludesExpiredBatchesWithStock() throws Exception {
        assertThat(ok(get("/expiring?withinHours=4"))
                        .valueStream()
                        .map(b -> b.get("id").asLong()))
                .containsExactly(expired.getId(), soon.getId(), bunBatchId());
        assertThat(ok(get("/expiring?withinHours=2"))
                        .valueStream()
                        .map(b -> b.get("id").asLong()))
                .containsExactly(expired.getId(), soon.getId());
        assertThat(get("/expiring?withinHours=0").getResponse().getStatus()).isEqualTo(400);
        assertThat(get("/expiring?withinHours=169").getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void movementHistoryIsNewestFirstWithFiltersAndPaging() throws Exception {
        JsonNode page = ok(get("/movements?size=3"));
        assertThat(page.get("page").get("totalElements").asInt())
                .as("5 receipts at TNG + 2 changes")
                .isEqualTo(7);
        assertThat(page.get("content")).hasSize(3);
        JsonNode newest = page.get("content").get(0);
        assertThat(newest.get("type").asString()).isEqualTo("RECEIPT_IN");
        assertThat(newest.get("variantId").asLong()).isEqualTo(bun.variant().getId());
        assertThat(newest.get("sku").asString()).isEqualTo(bun.variant().getSku());

        JsonNode ofBatch = ok(get("/movements?batchId=" + fresh.getId())).get("content");
        assertThat(ofBatch.valueStream().map(m -> m.get("type").asString())).containsExactly("RESERVE", "RECEIPT_IN");
        assertThat(ofBatch.get(0).get("availableDelta").asInt()).isEqualTo(-1);
        assertThat(ofBatch.get(0).get("reservedAfter").asInt()).isEqualTo(1);
        assertThat(ofBatch.get(0).get("batchNumber").asString()).isEqualTo(fresh.getBatchNumber());

        assertThat(ok(get("/movements?type=SALE_OUT")).get("content")).hasSize(1);
        assertThat(ok(get("/movements?variantId=" + bun.variant().getId())).get("content"))
                .hasSize(1);
        assertThat(ok(get("/movements?from=" + Instant.now().plus(1, ChronoUnit.HOURS)))
                        .get("content"))
                .isEmpty();
        assertThat(ok(get("/movements?to=" + Instant.now().minus(1, ChronoUnit.HOURS)))
                        .get("content"))
                .isEmpty();
        assertThat(get("/movements?type=sale_out").getResponse().getStatus()).isEqualTo(400);
        assertThat(get("/movements?size=201").getResponse().getStatus()).isEqualTo(400);
        assertThat(get("/movements?size=0").getResponse().getStatus()).isEqualTo(400);
    }

    private long bunBatchId() {
        return jdbc.queryForObject(
                "SELECT id FROM inventory_batch WHERE variant_id = ? AND branch_id = ?",
                Long.class,
                bun.variant().getId(),
                world.tng.getId());
    }

    private void apply(InventoryBatch batch, MovementKind kind, int quantity) {
        tx.executeWithoutResult(s -> {
            InventoryBatch locked =
                    batches.lockById(world.organizationId, batch.getId()).orElseThrow();
            locked.apply(kind, quantity);
            movements.save(StockMovement.of(
                    locked,
                    kind,
                    quantity,
                    new StockReference("TEST", "view-" + kind),
                    CurrentActor.SYSTEM,
                    null,
                    Instant.now()));
        });
        if (kind == MovementKind.RESERVE) {
            jdbc.update(
                    "INSERT INTO stock_allocation (organization_id, branch_id, purpose, reference_type,"
                            + " reference_id, request_hash, total_quantity, status, expires_at, created_at, created_by,"
                            + " updated_at, updated_by) VALUES (?, ?, 'ONLINE', 'TEST', ?, ?, " + quantity
                            + ", 'RESERVED',"
                            + " UTC_TIMESTAMP(6) + INTERVAL 15 MINUTE, UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6),"
                            + " 'SYSTEM')",
                    world.organizationId,
                    world.tng.getId(),
                    "view-" + kind,
                    "0".repeat(64));
            long allocation = allocationId("view-" + kind);
            insertItem(allocation, batch, quantity);
        } else if (kind == MovementKind.SALE_OUT) {
            jdbc.update(
                    "INSERT INTO stock_allocation (organization_id, branch_id, purpose, reference_type,"
                            + " reference_id, request_hash, total_quantity, status, created_at, created_by, updated_at,"
                            + " updated_by) VALUES (?, ?, 'COUNTER', 'TEST', ?, ?, " + quantity + ", 'SOLD',"
                            + " UTC_TIMESTAMP(6), 'SYSTEM',"
                            + " UTC_TIMESTAMP(6), 'SYSTEM')",
                    world.organizationId,
                    world.tng.getId(),
                    "view-" + kind,
                    "0".repeat(64));
            long allocation = allocationId("view-" + kind);
            insertItem(allocation, batch, quantity);
        }
    }

    private long allocationId(String referenceId) {
        return jdbc.queryForObject(
                "SELECT id FROM stock_allocation WHERE organization_id = ? AND reference_id = ?",
                Long.class,
                world.organizationId,
                referenceId);
    }

    private void insertItem(long allocation, InventoryBatch batch, int quantity) {
        jdbc.update(
                "INSERT INTO stock_allocation_item (organization_id, allocation_id, line_no, variant_id, batch_id,"
                        + " batch_number, batch_expires_at, quantity) VALUES (?, ?, 0, ?, ?, ?, ?, ?)",
                world.organizationId,
                allocation,
                batch.getVariantId(),
                batch.getId(),
                batch.getBatchNumber(),
                java.sql.Timestamp.from(batch.getExpiresAt()),
                quantity);
    }

    private MvcResult get(String suffix) throws Exception {
        return get(world.tng.getId(), suffix, staff);
    }

    private MvcResult get(long branchId, String suffix, String token) throws Exception {
        return api.call(HttpMethod.GET, "/api/v1/branches/" + branchId + "/inventory" + suffix, token, null);
    }

    private JsonNode ok(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(200);
        return api.body(result);
    }

    private static JsonNode row(JsonNode rows, long variantId) {
        return rows.valueStream()
                .filter(r -> r.get("variantId").asLong() == variantId)
                .findFirst()
                .orElseThrow();
    }
}
