package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.inventory.AllocationRequest.Line;
import com.bakeflow.inventory.application.ExpiryService;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.infrastructure.scheduling.BatchExpiryJob;
import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.shared.error.BakeFlowException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Expiry status job, expiry write-off and batch block (FR-BR-13, FR-BR-34, ADR-067, ADR-069). */
@InventoryIntegrationTest
class ExpiryIT extends InventoryItSupport {

    private static final String JOB_LOCK = "inventory.batch-expiry";

    @Autowired
    ExpiryService expiry;

    @Autowired
    BatchExpiryJob job;

    OrganizationApi api;
    BranchWorld world;
    long cake;
    String staff;
    String manager;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Expiry Bakery");
        cake = stockedItem(world, "Cake").variant().getId();
        staff = api.accessTokenOf(world.tngStaff);
        manager = api.accessTokenOf(world.tngManager);
        freeLock();
    }

    /**
     * Expires the job's lock instead of deleting the row: ShedLock remembers which lock rows it created and then only
     * updates them, so a deleted row would make every later run skip.
     */
    @AfterEach
    void freeLock() {
        jdbc.update("UPDATE shedlock SET lock_until = UTC_TIMESTAMP(3) - INTERVAL 1 SECOND WHERE name = ?", JOB_LOCK);
    }

    @Test
    void theJobMarksOnlyExpiredActiveBatchesAndIsIdempotent() {
        InventoryBatch expired = batch(4, -1);
        InventoryBatch fresh = batch(4, 24);
        InventoryBatch blocked = batch(4, -2);
        jdbc.update("UPDATE inventory_batch SET status = 'BLOCKED' WHERE id = ?", blocked.getId());
        long versionBefore = batchVersion(fresh.getId());

        assertThat(expiry.markExpiredBatches()).isGreaterThanOrEqualTo(1);
        assertThat(status(expired.getId())).isEqualTo("EXPIRED");
        assertThat(status(fresh.getId())).isEqualTo("ACTIVE");
        assertThat(batchVersion(fresh.getId())).as("never touched").isEqualTo(versionBefore);
        assertThat(status(blocked.getId())).isEqualTo("BLOCKED");
        long versionAfter = batchVersion(expired.getId());
        expiry.markExpiredBatches();
        assertThat(batchVersion(expired.getId())).as("idempotent").isEqualTo(versionAfter);
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM stock_movement WHERE batch_id = ?", Integer.class, expired.getId()))
                .as("status only, no ledger row")
                .isEqualTo(1);
    }

    @Test
    void shedLockPreventsASecondRunWhileTheLockIsHeld() {
        InventoryBatch first = batch(2, -1);
        job.markExpiredBatches();
        assertThat(status(first.getId())).isEqualTo("EXPIRED");
        InventoryBatch second = batch(2, -1);
        job.markExpiredBatches();
        assertThat(status(second.getId()))
                .as("a second run within lockAtLeastFor (30 s) is skipped")
                .isEqualTo("ACTIVE");
        jdbc.update("UPDATE shedlock SET lock_until = UTC_TIMESTAMP(3) - INTERVAL 1 SECOND WHERE name = ?", JOB_LOCK);
        job.markExpiredBatches();
        assertThat(status(second.getId())).isEqualTo("EXPIRED");
    }

    @Test
    void writeOffMovesAvailableUnitsOfExpiredBatchesOnly() throws Exception {
        InventoryBatch expired = batch(6, -1);
        InventoryBatch fresh = batch(6, 24);
        expect(writeOff(staff, List.of(expired.getId(), fresh.getId())), 409, "INVENTORY_BATCH_NOT_EXPIRED");
        assertThat(stock.available(expired.getId())).as("all-or-nothing").isEqualTo(6);

        JsonNode written = created(writeOff(staff, List.of(expired.getId())));
        assertThat(written).hasSize(1);
        assertThat(written.get(0).get("quantity").asInt()).isEqualTo(6);
        assertThat(written.get(0).has("value")).isFalse();
        long writeOffId = written.get(0).get("id").asLong();
        assertThat(stock.available(expired.getId())).isZero();
        assertThat(status(expired.getId())).isEqualTo("DEPLETED");
        Map<String, Object> movement = jdbc.queryForMap(
                "SELECT * FROM stock_movement WHERE batch_id = ? AND movement_type = 'EXPIRY_WRITE_OFF'",
                expired.getId());
        assertThat(movement.get("reference_type")).isEqualTo("EXPIRY_WRITE_OFF");
        assertThat(movement.get("reference_id")).isEqualTo(String.valueOf(writeOffId));
        assertThat(movement.get("wasted_delta")).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT quantity FROM expiry_write_off WHERE id = ?", Integer.class, writeOffId))
                .isEqualTo(6);
        assertThat(api.auditRows("INVENTORY_BATCH", expired.getId()).getFirst().get("action"))
                .isEqualTo("EXPIRED_STOCK_WRITTEN_OFF");
        expect(writeOff(staff, List.of(expired.getId())), 409, "INVENTORY_NOTHING_TO_WRITE_OFF");
    }

    @Test
    void stockReleasedFromAReservationAfterExpiryIsCoveredByTheNextWriteOff() throws Exception {
        InventoryBatch batch = batch(5, 24);
        inventory.allocate(new AllocationRequest(
                world.organizationId,
                world.tng.getId(),
                AllocationPurpose.ONLINE,
                new StockReference("TEST", "held"),
                List.of(new Line(cake, 2))));
        jdbc.update(
                "UPDATE inventory_batch SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 MINUTE,"
                        + " manufactured_at = UTC_TIMESTAMP(6) - INTERVAL 1 DAY WHERE id = ?",
                batch.getId());
        assertThat(created(writeOff(staff, List.of(batch.getId())))
                        .get(0)
                        .get("quantity")
                        .asInt())
                .isEqualTo(3);
        assertThat(stock.reserved(batch.getId()))
                .as("reserved units stay with the reservation")
                .isEqualTo(2);
        inventory.release(world.organizationId, new StockReference("TEST", "held"), ReleaseReason.EXPIRED);
        assertThat(stock.available(batch.getId())).isEqualTo(2);
        assertThat(created(writeOff(staff, List.of(batch.getId())))
                        .get(0)
                        .get("quantity")
                        .asInt())
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                        "SELECT qty_wasted FROM inventory_batch WHERE id = ?", Integer.class, batch.getId()))
                .isEqualTo(5);
    }

    @Test
    void blockedBatchesAreNotSoldReservationsOnThemCannotBeConsumedAndOnlyManagersBlock() throws Exception {
        InventoryBatch batch = batch(5, 24);
        inventory.allocate(new AllocationRequest(
                world.organizationId,
                world.tng.getId(),
                AllocationPurpose.ONLINE,
                new StockReference("TEST", "order"),
                List.of(new Line(cake, 2))));
        expect(status(staff, batch, "block", 2), 403, "SHARED_FORBIDDEN");
        expect(status(manager, batch, "block", 0), 409, "SHARED_CONFLICT");
        JsonNode blocked = ok(status(manager, batch, "block", batchVersion(batch.getId())));
        assertThat(blocked.get("status").asString()).isEqualTo("BLOCKED");
        assertThat(inventory.sellableQuantity(world.organizationId, world.tng.getId(), cake, AllocationPurpose.COUNTER))
                .isZero();
        try {
            inventory.consumeReservation(world.organizationId, new StockReference("TEST", "order"));
            throw new AssertionError("consume of a blocked batch must fail");
        } catch (BakeFlowException e) {
            assertThat(e.getErrorCode().code()).isEqualTo("INVENTORY_BATCH_BLOCKED");
        }
        expect(status(manager, batch, "block", batchVersion(batch.getId())), 409, "INVENTORY_BATCH_BLOCKED");
        assertThat(api.auditRows("INVENTORY_BATCH", batch.getId()).getFirst().get("action"))
                .isEqualTo("BATCH_BLOCKED");

        assertThat(ok(status(manager, batch, "unblock", batchVersion(batch.getId())))
                        .get("status")
                        .asString())
                .isEqualTo("ACTIVE");
        expect(status(manager, batch, "unblock", batchVersion(batch.getId())), 409, "INVENTORY_BATCH_NOT_BLOCKED");
        assertThat(inventory
                        .consumeReservation(world.organizationId, new StockReference("TEST", "order"))
                        .status())
                .isEqualTo(AllocationStatus.CONSUMED);
        InventoryBatch empty = batch(1, 24);
        inventory.allocate(new AllocationRequest(
                world.organizationId,
                world.tng.getId(),
                AllocationPurpose.COUNTER,
                new StockReference("TEST", "all"),
                List.of(new Line(cake, 4))));
        expect(status(manager, empty, "block", batchVersion(empty.getId())), 409, "INVENTORY_BATCH_EMPTY");
    }

    private InventoryBatch batch(int quantity, int hoursUntilExpiry) {
        return stock.batch(
                world.organizationId,
                world.tng.getId(),
                cake,
                quantity,
                Instant.now().plus(hoursUntilExpiry, ChronoUnit.HOURS));
    }

    private MvcResult writeOff(String token, List<Long> ids) throws Exception {
        return api.call(
                HttpMethod.POST,
                "/api/v1/branches/" + world.tng.getId() + "/inventory/expiry-write-offs",
                token,
                Map.of("batchIds", ids));
    }

    private MvcResult status(String token, InventoryBatch batch, String action, long version) throws Exception {
        return api.call(
                HttpMethod.POST,
                "/api/v1/branches/" + world.tng.getId() + "/inventory/batches/" + batch.getId() + "/" + action,
                token,
                Map.of("reason", "cream looked off", "version", version));
    }

    private String status(long batchId) {
        return jdbc.queryForObject("SELECT status FROM inventory_batch WHERE id = ?", String.class, batchId);
    }

    private long batchVersion(long batchId) {
        return jdbc.queryForObject("SELECT version FROM inventory_batch WHERE id = ?", Long.class, batchId);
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
}
