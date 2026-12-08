package com.bakeflow.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.shared.transaction.TransactionRetry;
import com.bakeflow.support.IntegrationTest;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Deadlock retry at the outermost transaction boundary (ADR-064, NFR-27) against real MySQL: a forced deadlock is
 * retried and succeeds; non-retryable errors and work inside a caller's transaction are not retried.
 */
@IntegrationTest
class TransactionRetryIT {

    @Autowired
    TransactionRetry retry;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    MeterRegistry meters;

    long first;
    long second;

    @BeforeEach
    void setUp() {
        first = widget("deadlock-1");
        second = widget("deadlock-2");
    }

    @Test
    void aForcedDeadlockIsRetriedAndBothTransactionsSucceed() throws Exception {
        String operation = "test.forced-deadlock";
        double before = retries(operation);
        CyclicBarrier bothHoldTheirFirstRow = new CyclicBarrier(2);
        AtomicInteger attempts = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> results = pool.invokeAll(List.of(
                    () -> lockBoth(operation, first, second, "a", bothHoldTheirFirstRow, attempts),
                    () -> lockBoth(operation, second, first, "b", bothHoldTheirFirstRow, attempts)));
            for (Future<String> result : results) {
                assertThat(result.get(60, TimeUnit.SECONDS)).isEqualTo("done");
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(attempts.get())
                .as("two first attempts plus exactly one retry of the deadlock victim")
                .isEqualTo(3);
        assertThat(retries(operation) - before).isEqualTo(1.0);
        assertThat(jdbc.queryForList("SELECT name FROM test_widget WHERE id IN (?, ?)", String.class, first, second))
                .as("the retried transaction's update was committed")
                .allMatch(name -> name.endsWith("-a") || name.endsWith("-b"));
    }

    @Test
    void nonRetryableErrorsAreThrownAfterOneAttempt() {
        AtomicInteger attempts = new AtomicInteger();
        assertThatThrownBy(() -> retry.runInTransaction("test.duplicate", () -> {
                    attempts.incrementAndGet();
                    jdbc.update(
                            "INSERT INTO test_widget (id, name, created_at, created_by, updated_at, updated_by)"
                                    + " VALUES (?, 'dup', UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM')",
                            first);
                }))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(attempts.get()).isEqualTo(1);

        AtomicInteger bugs = new AtomicInteger();
        assertThatThrownBy(() -> retry.runInTransaction("test.bug", () -> {
                    bugs.incrementAndGet();
                    throw new IllegalStateException("bug");
                }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(bugs.get()).isEqualTo(1);
    }

    @Test
    void insideACallersTransactionThereIsNoRetry() {
        AtomicInteger attempts = new AtomicInteger();
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> retry.runInTransaction("test.inner", () -> {
                    attempts.incrementAndGet();
                    throw new CannotAcquireLockException(
                            "simulated", new SQLException("Deadlock found", "40001", TransactionRetry.MYSQL_DEADLOCK));
                })))
                .isInstanceOf(CannotAcquireLockException.class);
        assertThat(attempts.get()).as("the caller's boundary decides").isEqualTo(1);
    }

    @Test
    void retriesStopAfterThreeAndTheLastErrorIsThrown() {
        AtomicInteger attempts = new AtomicInteger();
        assertThatThrownBy(() -> retry.runInTransaction("test.always-deadlock", () -> {
                    attempts.incrementAndGet();
                    throw new CannotAcquireLockException(
                            "simulated", new SQLException("Deadlock found", "40001", TransactionRetry.MYSQL_DEADLOCK));
                }))
                .isInstanceOf(CannotAcquireLockException.class);
        assertThat(attempts.get()).isEqualTo(1 + TransactionRetry.MAX_RETRIES);
    }

    /** Locks one row, waits (first attempt only) until the other thread holds its row, then locks the other row. */
    private String lockBoth(
            String operation, long one, long other, String tag, CyclicBarrier barrier, AtomicInteger attempts) {
        AtomicInteger mine = new AtomicInteger();
        retry.runInTransaction(operation, () -> {
            attempts.incrementAndGet();
            jdbc.queryForObject("SELECT id FROM test_widget WHERE id = ? FOR UPDATE", Long.class, one);
            if (mine.incrementAndGet() == 1) {
                try {
                    barrier.await(30, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
            jdbc.queryForObject("SELECT id FROM test_widget WHERE id = ? FOR UPDATE", Long.class, other);
            jdbc.update("UPDATE test_widget SET name = CONCAT('deadlock-', ?) WHERE id IN (?, ?)", tag, one, other);
        });
        return "done";
    }

    private double retries(String operation) {
        Counter counter = meters.find(TransactionRetry.METRIC)
                .tag("operation", operation)
                .tag("reason", "deadlock")
                .counter();
        return counter == null ? 0 : counter.count();
    }

    private long widget(String name) {
        jdbc.update(
                "INSERT INTO test_widget (name, created_at, created_by, updated_at, updated_by)"
                        + " VALUES (?, UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM')",
                name);
        return jdbc.queryForObject("SELECT MAX(id) FROM test_widget WHERE name = ?", Long.class, name);
    }
}
