package com.bakeflow.shared.error;

import java.util.Objects;

/**
 * Base class for all expected (business or client) errors. The {@link GlobalExceptionHandler} turns it into a
 * Problem Details response using its {@link ErrorCode}. The message becomes the response {@code detail}, so it
 * must be safe to show to users: no internal identifiers, SQL or stack information.
 */
public abstract class BakeFlowException extends RuntimeException {

    private final transient ErrorCode errorCode;

    protected BakeFlowException(ErrorCode errorCode, String detail) {
        super(detail);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    protected BakeFlowException(ErrorCode errorCode, String detail, Throwable cause) {
        super(detail, cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
