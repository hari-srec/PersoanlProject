package com.bakeflow.shared.error;

/**
 * The client edited an outdated copy (ADR-008 optimistic locking): the {@code version} it sent is not the current
 * one. {@code 409 SHARED_CONFLICT}. Concurrent commits detected by Hibernate's {@code @Version} check end in the same
 * response ({@code GlobalExceptionHandler}).
 */
public class StaleVersionException extends BakeFlowException {

    public static final String DETAIL = "Someone else changed this record. Reload and try again.";

    public StaleVersionException() {
        super(SharedErrorCode.CONFLICT, DETAIL);
    }

    /** Throws unless the version the client sent equals the entity's current version. */
    public static void requireVersion(long currentVersion, long clientVersion) {
        if (currentVersion != clientVersion) {
            throw new StaleVersionException();
        }
    }
}
