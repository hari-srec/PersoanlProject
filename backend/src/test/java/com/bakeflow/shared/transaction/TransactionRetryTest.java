package com.bakeflow.shared.transaction;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;

/** Which errors are retried (ADR-064): only MySQL 1213 (deadlock) and 1205 (lock-wait timeout), found anywhere. */
class TransactionRetryTest {

    @Test
    void deadlockAndLockWaitTimeoutAreRetryableWhereverTheyAreInTheCauseChain() {
        assertThat(TransactionRetry.retryableErrorCode(new CannotAcquireLockException(
                        "x", new RuntimeException(new SQLException("Deadlock found", "40001", 1213)))))
                .isEqualTo(1213);
        assertThat(TransactionRetry.retryableErrorCode(
                        new RuntimeException(new SQLException("Lock wait timeout exceeded", "HY000", 1205))))
                .isEqualTo(1205);
        SQLException chained = new SQLException("batch failed", "HY000", 0);
        chained.setNextException(new SQLException("Deadlock found", "40001", 1213));
        assertThat(TransactionRetry.retryableErrorCode(chained)).isEqualTo(1213);
    }

    @Test
    void everythingElseIsNotRetryable() {
        assertThat(TransactionRetry.retryableErrorCode(
                        new DataIntegrityViolationException("dup", new SQLException("Duplicate entry", "23000", 1062))))
                .isNull();
        assertThat(TransactionRetry.retryableErrorCode(new IllegalStateException("bug")))
                .isNull();
        assertThat(TransactionRetry.retryableErrorCode(new CannotAcquireLockException("no SQL cause")))
                .isNull();
    }
}
