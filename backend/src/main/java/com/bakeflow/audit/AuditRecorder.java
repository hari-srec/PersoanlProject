package com.bakeflow.audit;

/**
 * Published interface of the audit module (BR-15, NFR-29). Other modules inject this to record important business
 * changes.
 *
 * <p><b>Must be called inside the caller's {@code @Transactional} service method.</b> The audit row is written in
 * the <i>same</i> database transaction as the business change, so either both are saved or neither is. Calling it
 * without an active transaction throws {@code IllegalTransactionStateException}.
 *
 * <pre>{@code
 * @Transactional
 * public void approve(long adjustmentId) {
 *     StockAdjustment adjustment = ...;           // business change
 *     adjustment.approve(...);
 *     auditRecorder.record(AuditEntryRequest
 *             .of("STOCK_ADJUSTMENT_APPROVED", "STOCK_ADJUSTMENT", adjustment.getId())
 *             .withScope(adjustment.getOrganizationId(), adjustment.getBranchId())
 *             .withChange(before, after)
 *             .withSummary("Approved adjustment of -6 units"));
 * }
 * }</pre>
 *
 * The actor ({@code SYSTEM} until module 3.1), the time (UTC) and the correlation ID are filled in automatically.
 */
public interface AuditRecorder {

    void record(AuditEntryRequest entry);
}
