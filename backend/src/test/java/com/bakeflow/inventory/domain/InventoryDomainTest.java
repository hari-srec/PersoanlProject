package com.bakeflow.inventory.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.inventory.AllocationPurpose;
import com.bakeflow.inventory.AllocationRequest;
import com.bakeflow.inventory.AllocationStatus;
import com.bakeflow.inventory.StockReference;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Domain rules of batches, movement kinds and references (ADR-062, ADR-063, ADR-065). */
class InventoryDomainTest {

    private static final Instant MFG = Instant.parse("2026-12-08T00:30:00Z");
    private static final Instant EXP = MFG.plus(48, ChronoUnit.HOURS);

    @ParameterizedTest
    @EnumSource(MovementKind.class)
    void everyMovementKindKeepsTheQuantityIdentity(MovementKind kind) {
        assertThat(kind.received() + kind.adjusted())
                .isEqualTo(kind.available() + kind.reserved() + kind.sold() + kind.wasted() + kind.transferredOut());
        assertThat(kind.isInbound())
                .isEqualTo(kind == MovementKind.RECEIPT_IN
                        || kind == MovementKind.PRODUCTION_IN
                        || kind == MovementKind.TRANSFER_IN);
    }

    @Test
    void newBatchHoldsTheReceivedUnitsAsAvailable() {
        InventoryBatch batch = batch(10);
        assertThat(batch.getReceived()).isEqualTo(10);
        assertThat(batch.getAvailable()).isEqualTo(10);
        assertThat(batch.getReserved()).isZero();
        assertThat(batch.getStatus()).isEqualTo(BatchStatus.ACTIVE);
        assertIdentity(batch);
    }

    @Test
    void newBatchRejectsInvalidDatesQuantitiesAndSupplierLots() {
        assertThatThrownBy(() ->
                        InventoryBatch.create(1L, 2L, 3L, "TNG-261208-0001", BatchSource.RECEIPT, null, MFG, MFG, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> batch(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> batch(InventoryBatch.MAX_RECEIVED + 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> InventoryBatch.create(
                        1L, 2L, 3L, "TNG-261208-0001", BatchSource.RECEIPT, "<script>", MFG, EXP, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void movementsChangeQuantitiesByTheirPatternAndKeepTheIdentity() {
        InventoryBatch batch = batch(10);
        batch.apply(MovementKind.RESERVE, 3);
        batch.apply(MovementKind.SALE_OUT, 2);
        batch.apply(MovementKind.RESERVED_SALE_OUT, 1);
        batch.apply(MovementKind.RESERVATION_RELEASE, 2);
        batch.apply(MovementKind.ADJUSTMENT_OUT, 1);
        batch.apply(MovementKind.ADJUSTMENT_IN, 2);
        batch.apply(MovementKind.WASTAGE_OUT, 1);
        batch.apply(MovementKind.EXPIRY_WRITE_OFF, 1);
        batch.apply(MovementKind.TRANSFER_OUT, 1);
        assertThat(batch.getAvailable()).isEqualTo(5);
        assertThat(batch.getReserved()).isZero();
        assertThat(batch.getSold()).isEqualTo(3);
        assertThat(batch.getWasted()).isEqualTo(2);
        assertThat(batch.getAdjusted()).isEqualTo(1);
        assertThat(batch.getTransferredOut()).isEqualTo(1);
        assertIdentity(batch);
    }

    @Test
    void batchBecomesDepletedWhenEmptyAndActiveAgainWhenStockReturns() {
        InventoryBatch batch = batch(2);
        batch.apply(MovementKind.SALE_OUT, 2);
        assertThat(batch.getStatus()).isEqualTo(BatchStatus.DEPLETED);
        batch.apply(MovementKind.ADJUSTMENT_IN, 1);
        assertThat(batch.getStatus()).isEqualTo(BatchStatus.ACTIVE);
        batch.apply(MovementKind.RESERVE, 1);
        assertThat(batch.getStatus()).as("reserved units keep a batch open").isEqualTo(BatchStatus.ACTIVE);
        batch.apply(MovementKind.RESERVED_SALE_OUT, 1);
        assertThat(batch.getStatus()).isEqualTo(BatchStatus.DEPLETED);
    }

    @Test
    void quantitiesNeverGoNegativeAndInboundKindsCannotBeApplied() {
        InventoryBatch batch = batch(2);
        assertThatThrownBy(() -> batch.apply(MovementKind.SALE_OUT, 3)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> batch.apply(MovementKind.RESERVATION_RELEASE, 1))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> batch.apply(MovementKind.RECEIPT_IN, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> batch.apply(MovementKind.SALE_OUT, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(batch.getAvailable()).as("failed calls change nothing").isEqualTo(2);
    }

    @Test
    void expiryIsDerivedFromExpiresAtWithTheBoundaryCountingAsExpired() {
        InventoryBatch batch = batch(1);
        assertThat(batch.isExpiredAt(EXP.minusNanos(1000))).isFalse();
        assertThat(batch.isExpiredAt(EXP)).isTrue();
        assertThat(batch.isExpiredAt(EXP.plusSeconds(1))).isTrue();
    }

    @Test
    void expiryJobMarksOnlyActiveExpiredBatches() {
        InventoryBatch batch = batch(3);
        assertThat(batch.markExpiredIfDue(EXP.minusSeconds(1))).isFalse();
        assertThat(batch.markExpiredIfDue(EXP)).isTrue();
        assertThat(batch.getStatus()).isEqualTo(BatchStatus.EXPIRED);
        assertThat(batch.markExpiredIfDue(EXP.plusSeconds(60))).as("idempotent").isFalse();
        InventoryBatch blocked = batch(3);
        blocked.block();
        assertThat(blocked.markExpiredIfDue(EXP))
                .as("blocked batches are left alone")
                .isFalse();
    }

    @Test
    void blockingNeedsStockAndUnblockingRestoresActiveOrDepleted() {
        InventoryBatch batch = batch(2);
        batch.block();
        assertThat(batch.getStatus()).isEqualTo(BatchStatus.BLOCKED);
        assertThatThrownBy(batch::block).isInstanceOf(IllegalStateException.class);
        batch.unblock();
        assertThat(batch.getStatus()).isEqualTo(BatchStatus.ACTIVE);
        assertThatThrownBy(batch::unblock).isInstanceOf(IllegalStateException.class);
        batch.apply(MovementKind.SALE_OUT, 2);
        assertThatThrownBy(batch::block).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void adjustmentRequestsTieReasonsToDirectionsAndComputeTheValue() {
        assertThatThrownBy(() -> new StockAdjustment.Request(
                        AdjustmentDirection.DECREASE, 1, AdjustmentReason.FOUND_STOCK, "found"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StockAdjustment.Request(
                        AdjustmentDirection.INCREASE, 1, AdjustmentReason.QUALITY_HOLD, "hold"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        new StockAdjustment.Request(AdjustmentDirection.INCREASE, 0, AdjustmentReason.OTHER, "zero"))
                .isInstanceOf(IllegalArgumentException.class);
        InventoryBatch batch = savedBatch();
        StockAdjustment pending = StockAdjustment.request(
                batch,
                new StockAdjustment.Request(AdjustmentDirection.DECREASE, 3, AdjustmentReason.COUNT_CORRECTION, " x "),
                ApprovalReason.VALUE,
                new java.math.BigDecimal("180.50"),
                EXP);
        assertThat(pending.getValueAtCost()).isEqualByComparingTo("541.50");
        assertThat(pending.getComment()).isEqualTo("x");
        assertThat(pending.isRequiresApproval()).isTrue();
        assertThat(pending.getStatus()).isEqualTo(AdjustmentStatus.PENDING);
        assertThat(pending.isPendingPast(EXP)).isTrue();
        pending.markApplied(MFG, "STAFF:2", "ok");
        assertThat(pending.getStatus()).isEqualTo(AdjustmentStatus.APPLIED);
        assertThat(pending.getDecidedBy()).isEqualTo("STAFF:2");
        assertThatThrownBy(() -> pending.reject("STAFF:2", "no", MFG)).isInstanceOf(IllegalStateException.class);
        assertThat(AdjustmentDirection.INCREASE.movement()).isEqualTo(MovementKind.ADJUSTMENT_IN);
        assertThat(AdjustmentDirection.DECREASE.movement()).isEqualTo(MovementKind.ADJUSTMENT_OUT);
    }

    private static InventoryBatch savedBatch() {
        InventoryBatch batch = batch(10);
        org.springframework.test.util.ReflectionTestUtils.setField(batch, "id", 7L);
        return batch;
    }

    @Test
    void batchNumbersFollowTheOwnerFormat() {
        assertThat(BatchNumber.format("TNG", LocalDate.of(2026, 12, 8), 3)).isEqualTo("TNG-261208-0003");
        assertThat(BatchNumber.format("ANN", LocalDate.of(2027, 1, 31), 9999)).isEqualTo("ANN-270131-9999");
        assertThatThrownBy(() -> BatchNumber.format("tng", LocalDate.of(2026, 12, 8), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BatchNumber.format("TNG", LocalDate.of(2026, 12, 8), 10_000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BatchNumber.format("TNG", LocalDate.of(2026, 12, 8), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"invoice", "1NVOICE", "I", "INVOICE-1", "ABCDEFGHIJKLMNOPQRSTUVWXYZABCDE"})
    void referenceTypesMustBeUpperSnakeCase(String type) {
        assertThatThrownBy(() -> new StockReference(type, "1")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void referenceIdsArePrintableAndAtMost64Characters() {
        assertThat(new StockReference("INVOICE", "TNG-2026-000123").toString()).isEqualTo("INVOICE/TNG-2026-000123");
        assertThatThrownBy(() -> new StockReference("INVOICE", "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StockReference("INVOICE", " leading-space"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StockReference("INVOICE", "x".repeat(65)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StockReference("INVOICE", "tab\there"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requestsNeedOneToAHundredValidLines() {
        StockReference ref = new StockReference("TEST", "1");
        assertThatThrownBy(() -> new AllocationRequest(1, 2, AllocationPurpose.COUNTER, ref, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        List<AllocationRequest.Line> tooMany = java.util.stream.IntStream.range(0, 101)
                .mapToObj(i -> new AllocationRequest.Line(1, 1))
                .toList();
        assertThatThrownBy(() -> new AllocationRequest(1, 2, AllocationPurpose.COUNTER, ref, tooMany))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AllocationRequest.Line(1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AllocationRequest.Line(0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AllocationRequest.Line(1, AllocationRequest.MAX_LINE_QUANTITY + 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void counterAllocationsAreSoldAndOnlineAllocationsReserved() {
        assertThat(StockAllocation.initialStatus(AllocationPurpose.COUNTER)).isEqualTo(AllocationStatus.SOLD);
        assertThat(StockAllocation.initialStatus(AllocationPurpose.ONLINE)).isEqualTo(AllocationStatus.RESERVED);
    }

    private static InventoryBatch batch(int quantity) {
        return InventoryBatch.create(1L, 2L, 3L, "TNG-261208-0001", BatchSource.RECEIPT, "LOT 7/1", MFG, EXP, quantity);
    }

    private static void assertIdentity(InventoryBatch b) {
        assertThat(b.getReceived() + b.getAdjusted())
                .isEqualTo(b.getAvailable() + b.getReserved() + b.getSold() + b.getWasted() + b.getTransferredOut());
    }
}
