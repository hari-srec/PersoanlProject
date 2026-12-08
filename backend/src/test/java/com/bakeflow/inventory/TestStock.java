package com.bakeflow.inventory;

import com.bakeflow.inventory.domain.BatchSource;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.domain.MovementKind;
import com.bakeflow.inventory.domain.StockMovement;
import com.bakeflow.inventory.infrastructure.persistence.InventoryBatchRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockMovementRepository;
import com.bakeflow.shared.security.CurrentActor;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Test batches with any dates (including already expired ones, which a receipt refuses), always with their
 * {@code RECEIPT_IN} ledger row so the reconciliation holds.
 */
@Component
public class TestStock {

    private static final AtomicInteger SEQUENCE = new AtomicInteger((int) (Math.random() * 1_000_000));

    private final InventoryBatchRepository batches;
    private final StockMovementRepository movements;
    private final TransactionTemplate tx;
    private final JdbcTemplate jdbc;

    TestStock(
            InventoryBatchRepository batches,
            StockMovementRepository movements,
            TransactionTemplate tx,
            JdbcTemplate jdbc) {
        this.batches = batches;
        this.movements = movements;
        this.tx = tx;
        this.jdbc = jdbc;
    }

    /** A batch expiring at {@code expiresAt} (manufactured a day earlier) with {@code quantity} available units. */
    public InventoryBatch batch(long organizationId, long branchId, long variantId, int quantity, Instant expiresAt) {
        Instant exp = expiresAt.truncatedTo(ChronoUnit.MICROS);
        int n = SEQUENCE.incrementAndGet();
        String number =
                "TST-" + String.format("%06d", (n / 9_999) % 1_000_000) + "-" + String.format("%04d", n % 9_999 + 1);
        return tx.execute(s -> {
            InventoryBatch batch = batches.saveAndFlush(InventoryBatch.create(
                    organizationId,
                    branchId,
                    variantId,
                    number,
                    BatchSource.RECEIPT,
                    null,
                    exp.minus(1, ChronoUnit.DAYS),
                    exp,
                    quantity));
            movements.save(StockMovement.of(
                    batch,
                    MovementKind.RECEIPT_IN,
                    quantity,
                    new StockReference("TEST", number),
                    CurrentActor.SYSTEM,
                    null,
                    Instant.now()));
            return batch;
        });
    }

    /** Switches the variant on at the branch for POS and online (what the branch catalog screen does). */
    public void stockAt(long organizationId, long branchId, long variantId) {
        jdbc.update(
                "INSERT INTO branch_variant_availability (organization_id, branch_id, variant_id, available_pos,"
                        + " available_online, low_stock_threshold, created_at, created_by, updated_at, updated_by)"
                        + " VALUES (?, ?, ?, TRUE, TRUE, 0, UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM')"
                        + " ON DUPLICATE KEY UPDATE available_pos = TRUE, available_online = TRUE",
                organizationId,
                branchId,
                variantId);
    }

    public int available(long batchId) {
        return jdbc.queryForObject("SELECT qty_available FROM inventory_batch WHERE id = ?", Integer.class, batchId);
    }

    public int reserved(long batchId) {
        return jdbc.queryForObject("SELECT qty_reserved FROM inventory_batch WHERE id = ?", Integer.class, batchId);
    }
}
