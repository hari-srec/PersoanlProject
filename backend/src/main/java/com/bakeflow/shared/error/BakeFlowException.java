package com.bakeflow.shared.error;

import java.util.List;
import java.util.Objects;

/**
 * Base class for all expected (business or client) errors. The {@link GlobalExceptionHandler} turns it into a
 * Problem Details response using its {@link ErrorCode}. The message becomes the response {@code detail}, so it
 * must be safe to show to users: no internal identifiers, SQL or stack information.
 */
public abstract class BakeFlowException extends RuntimeException {

    private final transient ErrorCode errorCode;
    private final transient List<FieldErrorItem> fieldErrors;

    protected BakeFlowException(ErrorCode errorCode, String detail) {
        this(errorCode, detail, List.of());
    }

    /** With field-level problems, returned in the Problem Details {@code errors} list. */
    protected BakeFlowException(ErrorCode errorCode, String detail, List<FieldErrorItem> fieldErrors) {
        super(detail);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    protected BakeFlowException(ErrorCode errorCode, String detail, Throwable cause) {
        super(detail, cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
        this.fieldErrors = List.of();
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public List<FieldErrorItem> getFieldErrors() {
        return fieldErrors;
    }
}
