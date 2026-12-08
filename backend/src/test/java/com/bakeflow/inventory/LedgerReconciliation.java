package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The ledger reconciliation (ADR-063, NFR-22) as a test assertion, run after every inventory integration test by
 * {@link LedgerReconciliationExtension}:
 *
 * <ol>
 *   <li>For every batch, the sum of each delta column of its movements equals the batch's quantity column, and the
 *       latest movement's {@code available_after}/{@code reserved_after} equal the current values.
 *   <li>For every allocation, per batch: units taken ({@code SALE_OUT}/{@code RESERVE}) equal its items; units still
 *       reserved match its status ({@code RESERVED} = all, otherwise none); units sold match {@code SOLD}/
 *       {@code CONSUMED}.
 * </ol>
 */
public final class LedgerReconciliation {

    private LedgerReconciliation() {}

    public static void assertBalanced(JdbcTemplate jdbc) {
        List<String> batches = jdbc.queryForList(
                "SELECT CONCAT(b.batch_number, ' (id ', b.id, ')') FROM inventory_batch b"
                        + " LEFT JOIN (SELECT batch_id, SUM(received_delta) r, SUM(available_delta) a,"
                        + " SUM(reserved_delta) rs, SUM(sold_delta) s, SUM(wasted_delta) w, SUM(adjusted_delta) ad,"
                        + " SUM(transferred_out_delta) t, MAX(id) last_id FROM stock_movement GROUP BY batch_id) m"
                        + " ON m.batch_id = b.id LEFT JOIN stock_movement l ON l.id = m.last_id"
                        + " WHERE m.batch_id IS NULL OR m.r <> b.qty_received OR m.a <> b.qty_available"
                        + " OR m.rs <> b.qty_reserved OR m.s <> b.qty_sold OR m.w <> b.qty_wasted"
                        + " OR m.ad <> b.qty_adjusted OR m.t <> b.qty_transferred_out"
                        + " OR l.available_after <> b.qty_available OR l.reserved_after <> b.qty_reserved",
                String.class);
        assertThat(batches)
                .as("batches whose ledger does not add up to their quantities")
                .isEmpty();

        List<String> allocations = jdbc.queryForList(
                "SELECT CONCAT(a.reference_type, '/', a.reference_id, ' batch ', i.batch_id) FROM stock_allocation a"
                        + " JOIN (SELECT allocation_id, batch_id, SUM(quantity) q FROM stock_allocation_item"
                        + " GROUP BY allocation_id, batch_id) i ON i.allocation_id = a.id"
                        + " LEFT JOIN (SELECT organization_id, reference_type, reference_id, batch_id,"
                        + " SUM(CASE WHEN REGEXP_LIKE(movement_type, '^(SALE_OUT|RESERVE)$', 'c') THEN quantity"
                        + " ELSE 0 END) taken, SUM(reserved_delta) held, SUM(sold_delta) sold FROM stock_movement"
                        + " GROUP BY organization_id, reference_type, reference_id, batch_id) m"
                        + " ON m.organization_id = a.organization_id AND m.reference_type = a.reference_type"
                        + " AND m.reference_id = a.reference_id AND m.batch_id = i.batch_id"
                        + " WHERE m.batch_id IS NULL OR m.taken <> i.q"
                        + " OR m.held <> CASE WHEN a.status = 'RESERVED' THEN i.q ELSE 0 END"
                        + " OR m.sold <> CASE WHEN a.status IN ('SOLD', 'CONSUMED') THEN i.q ELSE 0 END",
                String.class);
        assertThat(allocations)
                .as("allocations whose items do not match the ledger")
                .isEmpty();
    }
}
