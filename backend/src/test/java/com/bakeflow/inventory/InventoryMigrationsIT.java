package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.catalog.TestCatalog;
import com.bakeflow.inventory.domain.BatchSource;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.domain.MovementKind;
import com.bakeflow.inventory.domain.StockMovement;
import com.bakeflow.inventory.infrastructure.persistence.BatchNumberSequence;
import com.bakeflow.inventory.infrastructure.persistence.InventoryBatchRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockMovementRepository;
import com.bakeflow.organization.TestOrganizations;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.security.CurrentActor;
import com.bakeflow.support.IntegrationTest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Database guarantees of the inventory tables (data-dictionary §7, ADR-062, ADR-063, ADR-065). */
@IntegrationTest
class InventoryMigrationsIT {

    private static final String STD = ", created_at, created_by, updated_at, updated_by";
    private static final String NOW = ", UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM'";
    private static final String HASH = "'" + "a".repeat(64) + "'";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    TestCatalog catalog;

    @Autowired
    OrganizationRepository organizations;

    @Autowired
    OrganizationSettingRepository settings;

    @Autowired
    BranchRepository branches;

    @Autowired
    InventoryBatchRepository batches;

    @Autowired
    StockMovementRepository movements;

    @Autowired
    BatchNumberSequence sequence;

    long orgId;
    long branchId;
    long variantId;
    long otherOrgId;
    long otherBranchId;

    @BeforeEach
    void setUp() {
        orgId = TestOrganizations.create(organizations, settings, "Inventory Schema Bakery")
                .getId();
        branchId = TestOrganizations.createBranch(branches, orgId, "TNG", "T. Nagar")
                .getId();
        variantId = catalog.item(orgId, "Schema", true).variant().getId();
        otherOrgId = TestOrganizations.create(organizations, settings, "Other Schema Bakery")
                .getId();
        otherBranchId = TestOrganizations.createBranch(branches, otherOrgId, "TNG", "T. Nagar")
                .getId();
    }

    @Test
    void batchChecksEnforceQuantitiesIdentityDatesAndFormats() {
        assertThat(insertBatch("TNG-261208-0001", "10, 10, 0, 0, 0, 0, 0", "'ACTIVE'"))
                .isEqualTo(1);
        assertThat(insertBatch("TNG-261208-0002", "10, 2, 3, 4, 1, 0, 0", "'ACTIVE'"))
                .isEqualTo(1);
        assertThat(insertBatch("TNG-261208-0003", "10, 0, 0, 7, 1, -2, 0", "'DEPLETED'"))
                .isEqualTo(1);

        assertCheckViolated(
                () -> insertBatch("TNG-261208-0010", "10, 9, 0, 0, 0, 0, 0", "'ACTIVE'"),
                "ck_inventory_batch_identity");
        assertCheckViolated(
                () -> insertBatch("TNG-261208-0011", "10, -1, 0, 11, 0, 0, 0", "'ACTIVE'"),
                "ck_inventory_batch_quantities");
        assertCheckViolated(
                () -> insertBatch("TNG-261208-0012", "10, 11, -1, 0, 0, 0, 0", "'ACTIVE'"),
                "ck_inventory_batch_quantities");
        assertCheckViolated(
                () -> insertBatch("TNG-261208-0013", "0, 0, 0, 0, 0, 0, 0", "'ACTIVE'"),
                "ck_inventory_batch_quantities");
        assertCheckViolated(
                () -> insertBatch("TNG-261208-0014", "10, 1, 0, 9, 0, 0, 0", "'DEPLETED'"),
                "ck_inventory_batch_depleted_empty");
        assertCheckViolated(
                () -> insertBatch("TNG-261208-0015", "10, 10, 0, 0, 0, 0, 0", "'active'"), "ck_inventory_batch_status");
        assertCheckViolated(
                () -> insertBatch("tng-261208-0016", "10, 10, 0, 0, 0, 0, 0", "'ACTIVE'"),
                "ck_inventory_batch_number_format");
        assertCheckViolated(
                () -> jdbc.update(batchInsert(
                        "TNG-261208-0017",
                        "'receipt'",
                        "NULL",
                        "UTC_TIMESTAMP(6)",
                        "UTC_TIMESTAMP(6) + INTERVAL 1 DAY",
                        "10, 10, 0, 0, 0, 0, 0",
                        "'ACTIVE'")),
                "ck_inventory_batch_source");
        assertCheckViolated(
                () -> jdbc.update(batchInsert(
                        "TNG-261208-0018",
                        "'RECEIPT'",
                        "'<lot>'",
                        "UTC_TIMESTAMP(6)",
                        "UTC_TIMESTAMP(6) + INTERVAL 1 DAY",
                        "10, 10, 0, 0, 0, 0, 0",
                        "'ACTIVE'")),
                "ck_inventory_batch_supplier_lot");
        assertCheckViolated(
                () -> jdbc.update(batchInsert(
                        "TNG-261208-0019",
                        "'RECEIPT'",
                        "NULL",
                        "UTC_TIMESTAMP(6)",
                        "UTC_TIMESTAMP(6)",
                        "10, 10, 0, 0, 0, 0, 0",
                        "'ACTIVE'")),
                "ck_inventory_batch_dates");
        long batch = batchId("TNG-261208-0001");
        assertCheckViolated(
                () -> jdbc.update(
                        "UPDATE inventory_batch SET qty_available = qty_available - 11,"
                                + " qty_sold = qty_sold + 11 WHERE id = ?",
                        batch),
                "ck_inventory_batch_quantities");
    }

    @Test
    void batchNumbersAreUniquePerBranchAndForeignKeysStayInTheOrganization() {
        insertBatch("TNG-261208-0001", "5, 5, 0, 0, 0, 0, 0", "'ACTIVE'");
        assertThatThrownBy(() -> insertBatch("TNG-261208-0001", "5, 5, 0, 0, 0, 0, 0", "'ACTIVE'"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_inventory_batch_branch_id_batch_number");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO inventory_batch (organization_id, branch_id, variant_id,"
                        + " batch_number, source, manufactured_at, expires_at, qty_received, qty_available" + STD
                        + ") VALUES (" + orgId + ", " + otherBranchId + ", " + variantId
                        + ", 'TNG-261208-0002', 'RECEIPT', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6) + INTERVAL 1 DAY, 1, 1"
                        + NOW + ")"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_inventory_batch_org_branch");
        long theirVariant = catalog.item(otherOrgId, "Theirs", true).variant().getId();
        assertThatThrownBy(() -> jdbc.update("INSERT INTO inventory_batch (organization_id, branch_id, variant_id,"
                        + " batch_number, source, manufactured_at, expires_at, qty_received, qty_available" + STD
                        + ") VALUES (" + orgId + ", " + branchId + ", " + theirVariant
                        + ", 'TNG-261208-0003', 'RECEIPT', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6) + INTERVAL 1 DAY, 1, 1"
                        + NOW + ")"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_inventory_batch_org_variant");
        assertThatThrownBy(() -> insertMovement(otherOrgId, batchId("TNG-261208-0001"), "'SALE_OUT'", 1, "0, -1, 0, 1"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_stock_movement_org_batch");
    }

    @Test
    void ledgerChecksEnforceTheIdentityPerRowAndFormats() {
        insertBatch("TNG-261208-0001", "5, 5, 0, 0, 0, 0, 0", "'ACTIVE'");
        long batch = batchId("TNG-261208-0001");
        assertThat(insertMovement(orgId, batch, "'RECEIPT_IN'", 5, "5, 5, 0, 0"))
                .isEqualTo(1);
        assertCheckViolated(
                () -> insertMovement(orgId, batch, "'SALE_OUT'", 1, "0, -1, 0, 0"), "ck_stock_movement_identity");
        assertCheckViolated(
                () -> insertMovement(orgId, batch, "'SALE_OUT'", 0, "0, 0, 0, 0"), "ck_stock_movement_quantity");
        assertCheckViolated(
                () -> insertMovement(orgId, batch, "'sale_out'", 1, "0, -1, 0, 1"), "ck_stock_movement_type");
        assertCheckViolated(
                () -> jdbc.update(
                        movementInsert(orgId, batch, "'SALE_OUT'", 1, "0, -1, 0, 1", "'invoice'", "'SYSTEM'")),
                "ck_stock_movement_reference_type");
        assertCheckViolated(
                () -> jdbc.update(
                        movementInsert(orgId, batch, "'SALE_OUT'", 1, "0, -1, 0, 1", "'INVOICE'", "'staff:1'")),
                "ck_stock_movement_created_by");
    }

    @Test
    void allocationChecksTiePurposeStatusExpiryAndReleaseReason() {
        assertThat(insertAllocation("C1", "'COUNTER'", "'SOLD'", "NULL", "NULL", "NULL"))
                .isEqualTo(1);
        assertThat(insertAllocation("O1", "'ONLINE'", "'RESERVED'", "UTC_TIMESTAMP(6)", "NULL", "NULL"))
                .isEqualTo(1);
        assertThat(insertAllocation(
                        "O2", "'ONLINE'", "'RELEASED'", "UTC_TIMESTAMP(6)", "'EXPIRED'", "UTC_TIMESTAMP(6)"))
                .isEqualTo(1);
        assertCheckViolated(
                () -> insertAllocation("X1", "'COUNTER'", "'RESERVED'", "NULL", "NULL", "NULL"),
                "ck_stock_allocation_purpose_status");
        assertCheckViolated(
                () -> insertAllocation("X2", "'ONLINE'", "'RESERVED'", "NULL", "NULL", "NULL"),
                "ck_stock_allocation_purpose_status");
        assertCheckViolated(
                () -> insertAllocation("X3", "'online'", "'reserved'", "UTC_TIMESTAMP(6)", "NULL", "NULL"),
                "ck_stock_allocation_purpose_status");
        assertCheckViolated(
                () -> insertAllocation("X4", "'ONLINE'", "'RESERVED'", "UTC_TIMESTAMP(6)", "'EXPIRED'", "NULL"),
                "ck_stock_allocation_release_reason");
        assertCheckViolated(
                () -> insertAllocation("X5", "'ONLINE'", "'CONSUMED'", "UTC_TIMESTAMP(6)", "NULL", "NULL"),
                "ck_stock_allocation_closed");
        assertThatThrownBy(() -> insertAllocation("C1", "'COUNTER'", "'SOLD'", "NULL", "NULL", "NULL"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_stock_allocation_reference");
    }

    @Test
    void adjustmentAndWriteOffChecks() {
        insertBatch("TNG-261208-0001", "5, 5, 0, 0, 0, 0, 0", "'ACTIVE'");
        long batch = batchId("TNG-261208-0001");
        assertThat(insertAdjustment(
                        batch, "'INCREASE'", "'FOUND_STOCK'", "'APPLIED'", "FALSE", "NULL", "NULL", "UTC_TIMESTAMP(6)"))
                .isEqualTo(1);
        assertThat(insertAdjustment(
                        batch,
                        "'DECREASE'",
                        "'COUNT_CORRECTION'",
                        "'PENDING'",
                        "TRUE",
                        "'NO_COST'",
                        "UTC_TIMESTAMP(6) + INTERVAL 48 HOUR",
                        "NULL"))
                .isEqualTo(1);
        assertCheckViolated(
                () -> insertAdjustment(
                        batch, "'DECREASE'", "'FOUND_STOCK'", "'APPLIED'", "FALSE", "NULL", "NULL", "UTC_TIMESTAMP(6)"),
                "ck_stock_adjustment_reason_direction");
        assertCheckViolated(
                () -> insertAdjustment(
                        batch,
                        "'INCREASE'",
                        "'QUALITY_HOLD'",
                        "'APPLIED'",
                        "FALSE",
                        "NULL",
                        "NULL",
                        "UTC_TIMESTAMP(6)"),
                "ck_stock_adjustment_reason_direction");
        assertCheckViolated(
                () -> insertAdjustment(
                        batch, "'increase'", "'OTHER'", "'APPLIED'", "FALSE", "NULL", "NULL", "UTC_TIMESTAMP(6)"),
                "ck_stock_adjustment_direction");
        assertCheckViolated(
                () -> insertAdjustment(
                        batch, "'INCREASE'", "'OTHER'", "'PENDING'", "TRUE", "'QUANTITY'", "NULL", "NULL"),
                "ck_stock_adjustment_pending");
        assertCheckViolated(
                () -> insertAdjustment(batch, "'INCREASE'", "'OTHER'", "'APPLIED'", "FALSE", "NULL", "NULL", "NULL"),
                "ck_stock_adjustment_applied");
        assertCheckViolated(
                () -> insertAdjustment(
                        batch, "'INCREASE'", "'OTHER'", "'APPLIED'", "FALSE", "'VALUE'", "NULL", "UTC_TIMESTAMP(6)"),
                "ck_stock_adjustment_approval_reason");
        assertCheckViolated(
                () -> jdbc.update("INSERT INTO expiry_write_off (organization_id, branch_id, batch_id,"
                        + " variant_id, quantity, created_at, created_by) VALUES (" + orgId + ", " + branchId + ", "
                        + batch + ", " + variantId + ", 0, UTC_TIMESTAMP(6), 'SYSTEM')"),
                "ck_expiry_write_off_quantity");
    }

    @SuppressWarnings("java:S107")
    private int insertAdjustment(
            long batch,
            String direction,
            String reason,
            String status,
            String requiresApproval,
            String approvalReason,
            String expiresAt,
            String appliedAt) {
        return jdbc.update("INSERT INTO stock_adjustment (organization_id, branch_id, batch_id, variant_id, direction,"
                + " quantity, reason, comment, status, requires_approval, approval_reason, expires_at, applied_at" + STD
                + ") VALUES (" + orgId + ", " + branchId + ", " + batch + ", " + variantId + ", " + direction
                + ", 1, " + reason + ", 'shelf count', " + status + ", " + requiresApproval + ", " + approvalReason
                + ", " + expiresAt + ", " + appliedAt + NOW + ")");
    }

    @Test
    void batchNumberSequenceCountsPerBranchAndDayAndStopsAt9999() {
        LocalDate day = LocalDate.of(2026, 12, 8);
        long secondBranch = TestOrganizations.createBranch(branches, orgId, "ANN", "Anna Nagar")
                .getId();
        assertThat(next(branchId, day)).isEqualTo(1);
        assertThat(next(branchId, day)).isEqualTo(2);
        assertThat(next(secondBranch, day)).isEqualTo(1);
        assertThat(next(branchId, day.plusDays(1))).isEqualTo(1);
        tx.executeWithoutResult(s -> {
            sequence.next(orgId, branchId, day);
            s.setRollbackOnly();
        });
        assertThat(next(branchId, day))
                .as("a rolled-back receipt also rolls back its number")
                .isEqualTo(3);
        jdbc.update(
                "UPDATE inventory_batch_sequence SET last_number = 9999 WHERE branch_id = ? AND business_date = ?",
                branchId,
                day);
        assertThatThrownBy(() -> next(branchId, day))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("9999");
    }

    @Test
    void entitiesMapToTheTables() {
        Instant mfg = Instant.now().truncatedTo(ChronoUnit.MICROS);
        long id = tx.execute(s -> {
            InventoryBatch batch = batches.saveAndFlush(InventoryBatch.create(
                    orgId,
                    branchId,
                    variantId,
                    "TNG-261208-0042",
                    BatchSource.RECEIPT,
                    "LOT-1",
                    mfg,
                    mfg.plus(1, ChronoUnit.DAYS),
                    7));
            movements.save(StockMovement.of(
                    batch,
                    MovementKind.RECEIPT_IN,
                    7,
                    new StockReference("STOCK_RECEIPT", batch.getBatchNumber()),
                    CurrentActor.staff(5, "BRANCH_STAFF"),
                    "corr-1",
                    mfg));
            batch.apply(MovementKind.SALE_OUT, 2);
            movements.save(StockMovement.of(
                    batch, MovementKind.SALE_OUT, 2, new StockReference("TEST", "1"), CurrentActor.SYSTEM, null, mfg));
            return batch.getId();
        });
        InventoryBatch loaded = batches.findByIdAndOrganizationId(id, orgId).orElseThrow();
        assertThat(loaded.getAvailable()).isEqualTo(5);
        assertThat(loaded.getSold()).isEqualTo(2);
        assertThat(loaded.getManufacturedAt()).isEqualTo(mfg);
        assertThat(loaded.getVersion()).isEqualTo(1);
        assertThat(batches.findByIdAndOrganizationId(id, otherOrgId)).isEmpty();
        assertThat(movements.findAllByOrganizationIdAndBatchIdOrderByIdAsc(orgId, id))
                .extracting(StockMovement::getType, StockMovement::getAvailableAfter, StockMovement::getCreatedBy)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(MovementKind.RECEIPT_IN, 7, "STAFF:5"),
                        org.assertj.core.groups.Tuple.tuple(MovementKind.SALE_OUT, 5, "SYSTEM"));
    }

    private int next(long branch, LocalDate day) {
        Integer value = tx.execute(s -> sequence.next(orgId, branch, day));
        return value == null ? -1 : value;
    }

    private int insertBatch(String number, String quantities, String status) {
        return jdbc.update(batchInsert(
                number,
                "'RECEIPT'",
                "NULL",
                "UTC_TIMESTAMP(6)",
                "UTC_TIMESTAMP(6) + INTERVAL 1 DAY",
                quantities,
                status));
    }

    @SuppressWarnings("java:S107")
    private String batchInsert(
            String number, String source, String lot, String mfg, String exp, String quantities, String status) {
        return "INSERT INTO inventory_batch (organization_id, branch_id, variant_id, batch_number, source,"
                + " supplier_lot, manufactured_at, expires_at, qty_received, qty_available, qty_reserved, qty_sold,"
                + " qty_wasted, qty_adjusted, qty_transferred_out, status" + STD + ") VALUES (" + orgId + ", "
                + branchId + ", " + variantId + ", '" + number + "', " + source + ", " + lot + ", " + mfg + ", " + exp
                + ", " + quantities + ", " + status + NOW + ")";
    }

    private long batchId(String number) {
        return jdbc.queryForObject(
                "SELECT id FROM inventory_batch WHERE batch_number = ? AND branch_id = ?",
                Long.class,
                number,
                branchId);
    }

    /** {@code deltas} = received, available, reserved, sold (the other deltas are 0). */
    private int insertMovement(long organizationId, long batch, String type, int quantity, String deltas) {
        return jdbc.update(movementInsert(organizationId, batch, type, quantity, deltas, "'TEST'", "'SYSTEM'"));
    }

    private String movementInsert(
            long organizationId,
            long batch,
            String type,
            int quantity,
            String deltas,
            String referenceType,
            String actor) {
        return "INSERT INTO stock_movement (organization_id, branch_id, variant_id, batch_id, movement_type, quantity,"
                + " received_delta, available_delta, reserved_delta, sold_delta, available_after, reserved_after,"
                + " reference_type, reference_id, created_at, created_by) VALUES (" + organizationId + ", " + branchId
                + ", " + variantId + ", " + batch + ", " + type + ", " + quantity + ", " + deltas + ", 0, 0, "
                + referenceType + ", '1', UTC_TIMESTAMP(6), " + actor + ")";
    }

    @SuppressWarnings("java:S107")
    private int insertAllocation(
            String ref, String purpose, String status, String expiresAt, String reason, String closedAt) {
        return jdbc.update("INSERT INTO stock_allocation (organization_id, branch_id, purpose, reference_type,"
                + " reference_id, request_hash, total_quantity, status, expires_at, release_reason, closed_at" + STD
                + ") VALUES (" + orgId + ", " + branchId + ", " + purpose + ", 'TEST', '" + ref + "', " + HASH
                + ", 1, " + status
                + ", " + expiresAt + ", " + reason + ", " + closedAt + NOW + ")");
    }

    /**
     * Raw rows inserted here have no balancing ledger rows; remove them so the reconciliation of the other inventory
     * tests (which checks every batch) stays meaningful.
     */
    @AfterEach
    void removeRawRows() {
        for (long organization : new long[] {orgId, otherOrgId}) {
            jdbc.update("DELETE FROM stock_adjustment WHERE organization_id = ?", organization);
            jdbc.update("DELETE FROM expiry_write_off WHERE organization_id = ?", organization);
            jdbc.update("DELETE FROM stock_allocation_item WHERE organization_id = ?", organization);
            jdbc.update("DELETE FROM stock_allocation WHERE organization_id = ?", organization);
            jdbc.update("DELETE FROM stock_movement WHERE organization_id = ?", organization);
            jdbc.update("DELETE FROM inventory_batch WHERE organization_id = ?", organization);
        }
    }

    private static void assertCheckViolated(ThrowingCallable insert, String constraint) {
        assertThatThrownBy(insert)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("Check constraint '" + constraint + "' is violated");
    }
}
