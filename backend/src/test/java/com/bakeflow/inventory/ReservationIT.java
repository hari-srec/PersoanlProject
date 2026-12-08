package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.inventory.AllocationRequest.Line;
import com.bakeflow.inventory.application.ReservationExpiryService;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.organization.BranchWorld;
import com.bakeflow.shared.error.BakeFlowException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Online reservations (BR-09, BR-10, AS-13, AS-14, AS-38, ADR-065, owner decision OQ-58: strict expiry). */
@InventoryIntegrationTest
class ReservationIT extends InventoryItSupport {

    @Autowired
    ReservationExpiryService expiry;

    BranchWorld world;
    long org;
    long tng;
    long cake;
    InventoryBatch batch;

    @BeforeEach
    void setUp() {
        world = newWorld(newApi(), "Reservation Bakery");
        org = world.organizationId;
        tng = world.tng.getId();
        cake = stockedItem(world, "Cake").variant().getId();
        batch = stock.batch(org, tng, cake, 5, Instant.now().plus(2, ChronoUnit.DAYS));
    }

    @Test
    void releaseRestoresStockAndRepeatingItChangesNothing() {
        reserve("order-1", 3);
        assertThat(stock.available(batch.getId())).isEqualTo(2);
        assertThat(stock.reserved(batch.getId())).isEqualTo(3);

        AllocationResult released = inventory.release(org, ref("order-1"), ReleaseReason.CANCELLED);
        assertThat(released.status()).isEqualTo(AllocationStatus.RELEASED);
        assertThat(stock.available(batch.getId())).isEqualTo(5);
        assertThat(stock.reserved(batch.getId())).isZero();
        Map<String, Object> row = allocationRow("order-1");
        assertThat(row.get("release_reason")).isEqualTo("CANCELLED");
        assertThat(row.get("closed_at")).isNotNull();
        assertThat(movementTypes("order-1")).containsExactly("RESERVE", "RESERVATION_RELEASE");

        assertThat(inventory
                        .release(org, ref("order-1"), ReleaseReason.CANCELLED)
                        .status())
                .isEqualTo(AllocationStatus.RELEASED);
        assertThat(movementTypes("order-1")).as("no second release row").hasSize(2);
        assertThat(stock.available(batch.getId())).isEqualTo(5);
    }

    @Test
    void consumingTurnsReservedIntoSoldOnce() {
        reserve("order-2", 2);
        AllocationResult consumed = inventory.consumeReservation(org, ref("order-2"));
        assertThat(consumed.status()).isEqualTo(AllocationStatus.CONSUMED);
        assertThat(stock.reserved(batch.getId())).isZero();
        assertThat(stock.available(batch.getId())).isEqualTo(3);
        assertThat(jdbc.queryForObject(
                        "SELECT qty_sold FROM inventory_batch WHERE id = ?", Integer.class, batch.getId()))
                .isEqualTo(2);
        assertThat(movementTypes("order-2")).containsExactly("RESERVE", "RESERVED_SALE_OUT");
        expectCode(() -> inventory.consumeReservation(org, ref("order-2")), "INVENTORY_RESERVATION_NOT_ACTIVE");
        expectCode(
                () -> inventory.release(org, ref("order-2"), ReleaseReason.CANCELLED),
                "INVENTORY_RESERVATION_NOT_ACTIVE");
    }

    @Test
    void consumeAfterReleaseFails() {
        reserve("order-3", 1);
        inventory.release(org, ref("order-3"), ReleaseReason.PAYMENT_FAILED);
        expectCode(() -> inventory.consumeReservation(org, ref("order-3")), "INVENTORY_RESERVATION_NOT_ACTIVE");
        expectCode(
                () -> inventory.extendReservation(
                        org, ref("order-3"), Instant.now().plus(1, ChronoUnit.HOURS)),
                "INVENTORY_RESERVATION_NOT_ACTIVE");
        assertThat(stock.available(batch.getId())).isEqualTo(5);
    }

    @Test
    void anExpiredReservationCannotBeConsumedOrExtendedAndTheJobReleasesIt() {
        reserve("order-4", 2);
        expire("order-4");
        expectCode(() -> inventory.consumeReservation(org, ref("order-4")), "INVENTORY_RESERVATION_EXPIRED");
        expectCode(
                () -> inventory.extendReservation(
                        org, ref("order-4"), Instant.now().plus(1, ChronoUnit.HOURS)),
                "INVENTORY_RESERVATION_EXPIRED");
        assertThat(stock.reserved(batch.getId()))
                .as("still held until released")
                .isEqualTo(2);

        assertThat(expiry.releaseExpired()).isGreaterThanOrEqualTo(1);
        Map<String, Object> row = allocationRow("order-4");
        assertThat(row.get("status")).isEqualTo("RELEASED");
        assertThat(row.get("release_reason")).isEqualTo("EXPIRED");
        assertThat(row.get("updated_by")).isEqualTo("SYSTEM");
        assertThat(stock.available(batch.getId())).isEqualTo(5);
        assertThat(jdbc.queryForObject(
                        "SELECT created_by FROM stock_movement WHERE organization_id = ? AND reference_id = 'order-4'"
                                + " AND movement_type = 'RESERVATION_RELEASE'",
                        String.class,
                        org))
                .isEqualTo("SYSTEM");
        assertThat(expiry.releaseExpired())
                .as("nothing left for this reservation")
                .isGreaterThanOrEqualTo(0);
        assertThat(movementTypes("order-4")).hasSize(2);
    }

    @Test
    void aReservedBatchThatExpiresBeforeHandoverCannotBeSoldButCanBeReleased() {
        reserve("order-5", 2);
        jdbc.update(
                "UPDATE inventory_batch SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 MINUTE,"
                        + " manufactured_at = UTC_TIMESTAMP(6) - INTERVAL 1 DAY WHERE id = ?",
                batch.getId());
        expectCode(() -> inventory.consumeReservation(org, ref("order-5")), "INVENTORY_BATCH_EXPIRED");
        assertThat(stock.reserved(batch.getId())).isEqualTo(2);
        inventory.release(org, ref("order-5"), ReleaseReason.NO_SHOW);
        assertThat(stock.available(batch.getId())).as("back on paper (BR-10)").isEqualTo(5);
        assertThat(inventory.sellableQuantity(org, tng, cake, AllocationPurpose.COUNTER))
                .as("but never allocatable again (written off in 3.6)")
                .isZero();
    }

    @Test
    void extendingMovesTheExpiryLaterOnlyAndKeepsTheReservationFromTheJob() {
        AllocationResult reserved = reserve("order-6", 1);
        Instant later = Instant.now().plus(3, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS);
        assertThat(inventory.extendReservation(org, ref("order-6"), later).expiresAt())
                .isEqualTo(later);
        assertThatThrownBy(() -> inventory.extendReservation(org, ref("order-6"), reserved.expiresAt()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> inventory.extendReservation(
                        org, ref("order-6"), Instant.now().plus(3, ChronoUnit.DAYS)))
                .isInstanceOf(IllegalArgumentException.class);
        expiry.releaseExpired();
        assertThat(allocationRow("order-6").get("status")).isEqualTo("RESERVED");
        assertThat(inventory.consumeReservation(org, ref("order-6")).status()).isEqualTo(AllocationStatus.CONSUMED);
    }

    @Test
    void counterSalesAndUnknownReferencesAreNotReservations() {
        inventory.allocate(
                new AllocationRequest(org, tng, AllocationPurpose.COUNTER, ref("bill-1"), List.of(new Line(cake, 1))));
        expectCode(
                () -> inventory.release(org, ref("bill-1"), ReleaseReason.OTHER), "INVENTORY_RESERVATION_NOT_ACTIVE");
        expectCode(() -> inventory.consumeReservation(org, ref("bill-1")), "INVENTORY_RESERVATION_NOT_ACTIVE");
        expectCode(() -> inventory.release(org, ref("nope"), ReleaseReason.OTHER), "SHARED_RESOURCE_NOT_FOUND");
        BranchWorld other = newWorld(newApi(), "Other Reservation Bakery");
        reserve("order-7", 1);
        expectCode(
                () -> inventory.release(other.organizationId, ref("order-7"), ReleaseReason.OTHER),
                "SHARED_RESOURCE_NOT_FOUND");
        assertThat(inventory.findAllocation(other.organizationId, ref("order-7")))
                .isEmpty();
    }

    private AllocationResult reserve(String reference, int quantity) {
        return inventory.allocate(new AllocationRequest(
                org, tng, AllocationPurpose.ONLINE, ref(reference), List.of(new Line(cake, quantity))));
    }

    private void expire(String reference) {
        jdbc.update(
                "UPDATE stock_allocation SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND"
                        + " WHERE organization_id = ? AND reference_id = ?",
                org,
                reference);
    }

    private Map<String, Object> allocationRow(String reference) {
        return jdbc.queryForMap(
                "SELECT * FROM stock_allocation WHERE organization_id = ? AND reference_id = ?", org, reference);
    }

    private List<String> movementTypes(String reference) {
        return jdbc.queryForList(
                "SELECT movement_type FROM stock_movement WHERE organization_id = ? AND reference_id = ? ORDER BY id",
                String.class,
                org,
                reference);
    }

    private static StockReference ref(String id) {
        return new StockReference("TEST", id);
    }

    private static void expectCode(ThrowingCallable call, String code) {
        assertThatThrownBy(call)
                .isInstanceOf(BakeFlowException.class)
                .extracting(e -> ((BakeFlowException) e).getErrorCode().code())
                .isEqualTo(code);
    }
}
