package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.bakeflow.catalog.TestCatalog;
import com.bakeflow.inventory.AllocationRequest.Line;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.organization.BranchWorld;
import com.bakeflow.shared.error.BakeFlowException;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.FieldErrorItem;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** FEFO allocation through {@link InventoryApi} (BR-04, BR-05, ADR-013, ADR-064, ADR-065). */
@InventoryIntegrationTest
class AllocationIT extends InventoryItSupport {

    BranchWorld world;
    long org;
    long tng;
    long cake;
    long bun;

    @BeforeEach
    void setUp() {
        world = newWorld(newApi(), "Allocation Bakery");
        org = world.organizationId;
        tng = world.tng.getId();
        cake = stockedItem(world, "Cake").variant().getId();
        bun = stockedItem(world, "Bun").variant().getId();
    }

    @Test
    void counterAllocationDrainsThreeBatchesInExpiryOrder() {
        Instant now = Instant.now();
        InventoryBatch third = stock.batch(org, tng, cake, 5, now.plus(3, ChronoUnit.DAYS));
        InventoryBatch first = stock.batch(org, tng, cake, 2, now.plus(1, ChronoUnit.DAYS));
        InventoryBatch second = stock.batch(org, tng, cake, 3, now.plus(2, ChronoUnit.DAYS));

        AllocationResult result = inventory.allocate(counter("bill-1", new Line(cake, 7)));

        assertThat(result.status()).isEqualTo(AllocationStatus.SOLD);
        assertThat(result.replayed()).isFalse();
        assertThat(result.expiresAt()).isNull();
        assertThat(result.lines()).hasSize(1);
        assertThat(result.lines().getFirst().quantity()).isEqualTo(7);
        assertThat(result.lines().getFirst().batches())
                .extracting(AllocationResult.BatchPick::batchId, AllocationResult.BatchPick::quantity)
                .containsExactly(tuple(first.getId(), 2), tuple(second.getId(), 3), tuple(third.getId(), 2));
        assertThat(result.lines().getFirst().batches().getFirst().batchNumber()).isEqualTo(first.getBatchNumber());
        assertThat(stock.available(first.getId())).isZero();
        assertThat(stock.available(second.getId())).isZero();
        assertThat(stock.available(third.getId())).isEqualTo(3);
        assertThat(status(first.getId())).isEqualTo("DEPLETED");
        assertThat(jdbc.queryForList(
                        "SELECT CONCAT(movement_type, ':', quantity) FROM stock_movement WHERE organization_id = ?"
                                + " AND reference_type = 'TEST' AND reference_id = 'bill-1' ORDER BY id",
                        String.class,
                        org))
                .as("one SALE_OUT row per touched batch")
                .containsExactly("SALE_OUT:2", "SALE_OUT:3", "SALE_OUT:2");
    }

    @Test
    void batchesWithTheSameExpiryAreTakenInIdOrder() {
        Instant expiry = Instant.now().plus(1, ChronoUnit.DAYS);
        InventoryBatch a = stock.batch(org, tng, cake, 1, expiry);
        InventoryBatch b = stock.batch(org, tng, cake, 1, expiry);
        AllocationResult result = inventory.allocate(counter("tie", new Line(cake, 1)));
        assertThat(result.lines().getFirst().batches().getFirst().batchId()).isEqualTo(Math.min(a.getId(), b.getId()));
    }

    @Test
    void expiredBatchesAreNeverAllocatedEvenWhileTheirStatusIsStillActive() {
        Instant now = Instant.now();
        InventoryBatch expired = stock.batch(org, tng, cake, 10, now.minus(1, ChronoUnit.MINUTES));
        InventoryBatch fresh = stock.batch(org, tng, cake, 2, now.plus(1, ChronoUnit.DAYS));
        assertThat(status(expired.getId())).isEqualTo("ACTIVE");

        assertThatThrownBy(() -> inventory.allocate(counter("too-many", new Line(cake, 3))))
                .isInstanceOfSatisfying(
                        InsufficientStockException.class,
                        e -> assertThat(e.shortages())
                                .containsExactly(new InsufficientStockException.Shortage(0, cake, 3, 2)));
        AllocationResult result = inventory.allocate(counter("fits", new Line(cake, 2)));
        assertThat(result.lines().getFirst().batches())
                .extracting(AllocationResult.BatchPick::batchId)
                .containsExactly(fresh.getId());
        assertThat(stock.available(expired.getId())).isEqualTo(10);
        assertThat(inventory.sellableQuantity(org, tng, cake, AllocationPurpose.COUNTER))
                .isZero();
    }

    @Test
    void blockedAndExpiredStatusBatchesAreNotAllocated() {
        Instant later = Instant.now().plus(1, ChronoUnit.DAYS);
        InventoryBatch blocked = stock.batch(org, tng, cake, 5, later);
        InventoryBatch markedExpired = stock.batch(org, tng, cake, 5, later);
        jdbc.update("UPDATE inventory_batch SET status = 'BLOCKED' WHERE id = ?", blocked.getId());
        jdbc.update("UPDATE inventory_batch SET status = 'EXPIRED' WHERE id = ?", markedExpired.getId());
        assertThatThrownBy(() -> inventory.allocate(counter("blocked", new Line(cake, 1))))
                .isInstanceOf(InsufficientStockException.class);
    }

    @Test
    void onlineAllocationRespectsTheOrganizationCutoffAndReserves() {
        Instant now = Instant.now();
        InventoryBatch soon = stock.batch(org, tng, cake, 5, now.plus(1, ChronoUnit.HOURS));
        InventoryBatch later = stock.batch(org, tng, cake, 2, now.plus(1, ChronoUnit.DAYS));
        assertThat(inventory.sellableQuantity(org, tng, cake, AllocationPurpose.ONLINE))
                .isEqualTo(2);
        assertThat(inventory.sellableQuantity(org, tng, cake, AllocationPurpose.COUNTER))
                .isEqualTo(7);

        assertThatThrownBy(() -> inventory.allocate(online("cart-1", new Line(cake, 3))))
                .isInstanceOfSatisfying(
                        InsufficientStockException.class,
                        e -> assertThat(e.shortages().getFirst().sellable())
                                .as("the batch inside the 2 h cut-off is not offered online (AS-27)")
                                .isEqualTo(2));

        AllocationResult reserved = inventory.allocate(online("cart-2", new Line(cake, 2)));
        assertThat(reserved.status()).isEqualTo(AllocationStatus.RESERVED);
        assertThat(reserved.lines().getFirst().batches().getFirst().batchId()).isEqualTo(later.getId());
        assertThat(Duration.between(now, reserved.expiresAt()))
                .as("15-minute checkout reservation (AS-13)")
                .isBetween(Duration.ofMinutes(15), Duration.ofMinutes(16));
        assertThat(stock.available(later.getId())).isZero();
        assertThat(stock.reserved(later.getId())).isEqualTo(2);

        AllocationResult counter = inventory.allocate(counter("bill-soon", new Line(cake, 3)));
        assertThat(counter.lines().getFirst().batches().getFirst().batchId())
                .as("the counter may still sell it until expiry")
                .isEqualTo(soon.getId());

        jdbc.update("UPDATE organization_setting SET online_sale_cutoff_minutes = 0 WHERE organization_id = ?", org);
        assertThat(inventory
                        .allocate(online("cart-3", new Line(cake, 2)))
                        .lines()
                        .getFirst()
                        .batches())
                .extracting(AllocationResult.BatchPick::batchId)
                .as("the cut-off is read from the organization setting on every call")
                .containsExactly(soon.getId());
    }

    @Test
    void allOrNothingLeavesEverythingUnchangedWhenOneLineIsShort() {
        Instant later = Instant.now().plus(1, ChronoUnit.DAYS);
        InventoryBatch cakes = stock.batch(org, tng, cake, 10, later);
        InventoryBatch buns = stock.batch(org, tng, bun, 1, later);

        assertThatThrownBy(() -> inventory.allocate(counter("short", new Line(cake, 4), new Line(bun, 3))))
                .isInstanceOfSatisfying(InsufficientStockException.class, e -> {
                    assertThat(e.shortages()).containsExactly(new InsufficientStockException.Shortage(1, bun, 3, 1));
                    assertThat(e.getFieldErrors())
                            .containsExactly(new FieldErrorItem("lines[1].quantity", "Requested 3, sellable 1"));
                    assertThat(e.getErrorCode().code()).isEqualTo("INVENTORY_INSUFFICIENT_STOCK");
                });
        assertThat(stock.available(cakes.getId())).isEqualTo(10);
        assertThat(stock.available(buns.getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM stock_allocation WHERE organization_id = ?", Integer.class, org))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM stock_movement WHERE organization_id = ? AND movement_type = 'SALE_OUT'",
                        Integer.class,
                        org))
                .isZero();
    }

    @Test
    void theSameReferenceTwiceAllocatesOnceAndADifferentRequestIsRejected() {
        InventoryBatch batch = stock.batch(org, tng, cake, 10, Instant.now().plus(1, ChronoUnit.DAYS));
        AllocationResult first = inventory.allocate(counter("bill-retry", new Line(cake, 3)));
        AllocationResult again = inventory.allocate(counter("bill-retry", new Line(cake, 3)));
        assertThat(again.replayed()).isTrue();
        assertThat(again.allocationId()).isEqualTo(first.allocationId());
        assertThat(again.lines()).isEqualTo(first.lines());
        assertThat(stock.available(batch.getId())).as("allocated once").isEqualTo(7);

        assertThatThrownBy(() -> inventory.allocate(counter("bill-retry", new Line(cake, 4))))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BakeFlowException) e).getErrorCode().code())
                .isEqualTo("INVENTORY_REFERENCE_REUSED");
        assertThatThrownBy(() -> inventory.allocate(online("bill-retry", "TEST", new Line(cake, 3))))
                .extracting(e -> ((BakeFlowException) e).getErrorCode().code())
                .isEqualTo("INVENTORY_REFERENCE_REUSED");
        assertThat(inventory.findAllocation(org, new StockReference("TEST", "bill-retry")))
                .get()
                .extracting(AllocationResult::allocationId)
                .isEqualTo(first.allocationId());
        assertThat(stock.available(batch.getId())).isEqualTo(7);
    }

    @Test
    void severalLinesForOneVariantDrawFromTheBatchesInTurnWithOneLedgerRowPerBatch() {
        Instant now = Instant.now();
        InventoryBatch a = stock.batch(org, tng, cake, 4, now.plus(1, ChronoUnit.DAYS));
        InventoryBatch b = stock.batch(org, tng, cake, 4, now.plus(2, ChronoUnit.DAYS));
        AllocationResult result = inventory.allocate(counter("two-lines", new Line(cake, 3), new Line(cake, 2)));
        assertThat(result.lines().get(0).batches())
                .extracting(AllocationResult.BatchPick::batchId, AllocationResult.BatchPick::quantity)
                .containsExactly(tuple(a.getId(), 3));
        assertThat(result.lines().get(1).batches())
                .extracting(AllocationResult.BatchPick::batchId, AllocationResult.BatchPick::quantity)
                .containsExactly(tuple(a.getId(), 1), tuple(b.getId(), 1));
        assertThat(jdbc.queryForList(
                        "SELECT CONCAT(batch_id, ':', quantity) FROM stock_movement WHERE organization_id = ?"
                                + " AND reference_id = 'two-lines' ORDER BY id",
                        String.class,
                        org))
                .containsExactly(a.getId() + ":4", b.getId() + ":1");
    }

    @Test
    void inactiveOrForeignBranchesAndInactiveOrganizationsAreRefused() {
        stock.batch(org, tng, cake, 5, Instant.now().plus(1, ChronoUnit.DAYS));
        BranchWorld other = newWorld(newApi(), "Other Allocation Bakery");
        assertThatThrownBy(() -> inventory.allocate(new AllocationRequest(
                        org, other.tng.getId(), AllocationPurpose.COUNTER, ref("foreign"), List.of(new Line(cake, 1)))))
                .extracting(e -> ((BakeFlowException) e).getErrorCode().code())
                .isEqualTo("SHARED_RESOURCE_NOT_FOUND");
        jdbc.update("UPDATE branch SET is_active = FALSE WHERE id = ?", tng);
        assertThatThrownBy(() -> inventory.allocate(counter("inactive-branch", new Line(cake, 1))))
                .extracting(e -> ((BakeFlowException) e).getErrorCode().code())
                .isEqualTo("INVENTORY_BRANCH_INACTIVE");
        jdbc.update("UPDATE branch SET is_active = TRUE WHERE id = ?", tng);
        jdbc.update("UPDATE organization SET is_active = FALSE WHERE id = ?", org);
        assertThatThrownBy(() -> inventory.allocate(counter("inactive-org", new Line(cake, 1))))
                .extracting(e -> ((BakeFlowException) e).getErrorCode().code())
                .isEqualTo("ORGANIZATION_INACTIVE");
    }

    @Test
    void anotherOrganizationsVariantsHaveNoStockHere() {
        TestCatalog.Item theirs = catalog.item(newWorld(newApi(), "Theirs Bakery").organizationId, "Theirs", true);
        assertThatThrownBy(() -> inventory.allocate(
                        counter("theirs", new Line(theirs.variant().getId(), 1))))
                .isInstanceOf(InsufficientStockException.class);
    }

    private String status(long batchId) {
        return jdbc.queryForObject("SELECT status FROM inventory_batch WHERE id = ?", String.class, batchId);
    }

    private AllocationRequest counter(String reference, Line... lines) {
        return new AllocationRequest(org, tng, AllocationPurpose.COUNTER, ref(reference), List.of(lines));
    }

    private AllocationRequest online(String reference, Line... lines) {
        return new AllocationRequest(org, tng, AllocationPurpose.ONLINE, ref(reference), List.of(lines));
    }

    private AllocationRequest online(String reference, String type, Line... lines) {
        return new AllocationRequest(
                org, tng, AllocationPurpose.ONLINE, new StockReference(type, reference), List.of(lines));
    }

    private static StockReference ref(String id) {
        return new StockReference("TEST", id);
    }
}
