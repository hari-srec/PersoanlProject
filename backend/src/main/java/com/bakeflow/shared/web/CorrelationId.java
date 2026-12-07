package com.bakeflow.shared.web;

import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;

/**
 * Access to the current request's correlation ID (NFR-45). It is stored in the logging MDC under
 * {@link #MDC_KEY}, so every log line of the request carries it, and it is returned as {@code traceId} in error
 * responses.
 */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    private CorrelationId() {}

    /** The current correlation ID, or {@code null} outside a request (for example in a scheduled job). */
    public static @Nullable String current() {
        return MDC.get(MDC_KEY);
    }
}
