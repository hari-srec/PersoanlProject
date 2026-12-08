package com.bakeflow.inventory.infrastructure.persistence;

import com.bakeflow.inventory.domain.BatchNumber;
import com.bakeflow.inventory.domain.InventoryErrorCode;
import com.bakeflow.shared.error.BusinessRuleException;
import java.time.LocalDate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Daily batch-number counter per branch (ADR-062). One statement increments (or creates) the row and records the new
 * value in the connection's {@code LAST_INSERT_ID()}; the row lock is held until commit, so numbers are unique and a
 * rolled-back receipt also rolls back its number. Must run inside the caller's transaction.
 */
@Component
public class BatchNumberSequence {

    private final JdbcTemplate jdbc;

    public BatchNumberSequence(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** The next sequence value for the branch on the IST business date (1 – 9999). */
    public int next(long organizationId, long branchId, LocalDate businessDate) {
        try {
            jdbc.update(
                    "INSERT INTO inventory_batch_sequence (organization_id, branch_id, business_date, last_number)"
                            + " VALUES (?, ?, ?, LAST_INSERT_ID(1))"
                            + " ON DUPLICATE KEY UPDATE last_number = LAST_INSERT_ID(last_number + 1)",
                    organizationId,
                    branchId,
                    businessDate);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessRuleException(
                    InventoryErrorCode.BATCH_SEQUENCE_EXHAUSTED,
                    "No batch numbers are left for this branch today (limit " + BatchNumber.MAX_SEQUENCE + ").");
        }
        Integer value = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Integer.class);
        if (value == null || value < 1) {
            throw new IllegalStateException("batch number sequence returned " + value);
        }
        return value;
    }
}
