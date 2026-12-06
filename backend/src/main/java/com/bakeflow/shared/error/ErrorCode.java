package com.bakeflow.shared.error;

import org.springframework.http.HttpStatus;

/**
 * A stable, machine-readable error code (ADR-028), for example {@code INVENTORY_INSUFFICIENT_STOCK}.
 *
 * <p>Each module defines its own codes as an enum implementing this interface. Codes follow the pattern
 * {@code <MODULE>_<ERROR>} and must never change once released, because clients switch on them.
 */
public interface ErrorCode {

    /** The code sent to clients, for example {@code SHARED_VALIDATION_FAILED}. */
    String code();

    /** The HTTP status this error maps to. */
    HttpStatus status();

    /** A short, human-readable summary that does not change between occurrences. */
    String title();
}
