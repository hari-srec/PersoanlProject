package com.bakeflow.shared.error;

import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * A valid request that cannot be carried out because of a business rule or the current state.
 *
 * <ul>
 *   <li><b>409 Conflict</b> – state conflict, for example insufficient stock or a concurrent change.
 *   <li><b>422 Unprocessable Content</b> – rule violation, for example the refund window has passed.
 * </ul>
 *
 * Modules pass their own {@link ErrorCode}; its status must be 409 or 422.
 */
public class BusinessRuleException extends BakeFlowException {

    public BusinessRuleException(ErrorCode errorCode, String detail) {
        super(requireBusinessStatus(errorCode), detail);
    }

    /** With per-field or per-line problems, returned in the Problem Details {@code errors} list. */
    public BusinessRuleException(ErrorCode errorCode, String detail, List<FieldErrorItem> errors) {
        super(requireBusinessStatus(errorCode), detail, errors);
    }

    private static ErrorCode requireBusinessStatus(ErrorCode errorCode) {
        HttpStatus status = errorCode.status();
        if (status != HttpStatus.CONFLICT && status != HttpStatus.UNPROCESSABLE_CONTENT) {
            throw new IllegalArgumentException("BusinessRuleException needs a 409 or 422 error code but got " + status
                    + " for " + errorCode.code());
        }
        return errorCode;
    }
}
