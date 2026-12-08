package com.bakeflow.shared.transaction;

import com.bakeflow.shared.web.CorrelationId;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.SQLException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs work in a transaction and retries the <b>whole transaction</b> on a MySQL deadlock (1213) or lock-wait timeout
 * (1205), at most {@link #MAX_RETRIES} times with a short random backoff (ADR-064, NFR-27). Any other error is
 * thrown at once.
 *
 * <p>Retries happen only at the <b>outermost</b> boundary: if a transaction is already active, the work simply joins
 * it and an error propagates to the caller, whose own boundary decides (a rolled-back inner attempt cannot be
 * repeated inside the same transaction). A failed attempt leaves nothing behind (rollback), and inventory operations
 * are idempotent per reference, so a retry is safe. Every retry is logged with the correlation ID and counted in
 * {@code bakeflow.transaction.retries} (tags {@code operation}, {@code reason}).
 */
@Component
public class TransactionRetry {

    public static final int MAX_RETRIES = 3;
    public static final int MYSQL_DEADLOCK = 1213;
    public static final int MYSQL_LOCK_WAIT_TIMEOUT = 1205;
    public static final String METRIC = "bakeflow.transaction.retries";

    private static final Logger log = LoggerFactory.getLogger(TransactionRetry.class);

    private final TransactionTemplate template;
    private final MeterRegistry meters;

    public TransactionRetry(PlatformTransactionManager transactionManager, MeterRegistry meters) {
        this.template = new TransactionTemplate(transactionManager);
        this.meters = meters;
    }

    /** Runs {@code work} in a new transaction with retries, or inside the caller's active transaction without. */
    public <T> T inTransaction(String operation, Supplier<T> work) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return work.get();
        }
        for (int attempt = 1; ; attempt++) {
            try {
                return template.execute(status -> work.get());
            } catch (RuntimeException e) {
                Integer code = retryableErrorCode(e);
                if (code == null || attempt > MAX_RETRIES) {
                    throw e;
                }
                String reason = code == MYSQL_DEADLOCK ? "deadlock" : "lock_wait_timeout";
                counter(operation, reason).increment();
                log.warn(
                        "Transaction {} failed with {} (attempt {} of {}), retrying; correlationId={}",
                        operation,
                        reason,
                        attempt,
                        MAX_RETRIES + 1,
                        CorrelationId.current());
                backoff(attempt);
            }
        }
    }

    /** {@link #inTransaction} for work without a result. */
    public void runInTransaction(String operation, Runnable work) {
        inTransaction(operation, () -> {
            work.run();
            return null;
        });
    }

    /** The MySQL error code 1213 or 1205 anywhere in the cause chain, otherwise {@code null} (not retryable). */
    static @Nullable Integer retryableErrorCode(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof SQLException sql) {
                for (SQLException s = sql; s != null; s = s.getNextException()) {
                    if (s.getErrorCode() == MYSQL_DEADLOCK || s.getErrorCode() == MYSQL_LOCK_WAIT_TIMEOUT) {
                        return s.getErrorCode();
                    }
                }
            }
        }
        return null;
    }

    private Counter counter(String operation, String reason) {
        return Counter.builder(METRIC)
                .description("Transactions retried after a deadlock or lock-wait timeout")
                .tag("operation", operation)
                .tag("reason", reason)
                .register(meters);
    }

    private static void backoff(int attempt) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(10, 50) * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while waiting to retry a transaction", e);
        }
    }
}
